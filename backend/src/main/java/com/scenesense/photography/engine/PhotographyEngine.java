package com.scenesense.photography.engine;

import com.scenesense.analysis.scene.SceneFacts.Challenge;
import com.scenesense.analysis.scene.SceneFacts.Distance;
import com.scenesense.analysis.scene.SceneFacts.LightSource;
import com.scenesense.analysis.scene.SceneFacts.Motion;
import com.scenesense.analysis.scene.SceneFacts.SceneCategory;
import com.scenesense.analysis.scene.SceneFacts.SubjectKind;
import com.scenesense.photography.engine.ExposurePlan.BlurKind;
import com.scenesense.photography.engine.ExposurePlan.SubjectLimit;
import com.scenesense.photography.equipment.CameraSpec;
import com.scenesense.photography.equipment.EquipmentDetails;
import com.scenesense.photography.equipment.ExposureMode;
import com.scenesense.photography.equipment.FocusArea;
import com.scenesense.photography.equipment.FocusMode;
import com.scenesense.photography.equipment.MeteringMode;
import com.scenesense.photography.equipment.SpecSource;
import com.scenesense.photography.exposure.ExposureMath;
import com.scenesense.photography.exposure.Stop;
import com.scenesense.photography.intent.IntentCatalog;
import com.scenesense.photography.intent.IntentProfile;
import com.scenesense.photography.intent.IntentProfile.ApertureStrategy;
import com.scenesense.photography.intent.IntentProfile.Condition;
import com.scenesense.photography.intent.IntentProfile.FitCondition;
import com.scenesense.photography.intent.IntentProfile.WhenTooBright;
import com.scenesense.photography.intent.Priorities;
import com.scenesense.photography.intent.Priorities.Priority;
import com.scenesense.photography.model.Alternative;
import com.scenesense.photography.model.CompensationDirection;
import com.scenesense.photography.model.EvidenceSource;
import com.scenesense.photography.model.Explanation;
import com.scenesense.photography.model.MeteredExposure;
import com.scenesense.photography.model.Notice;
import com.scenesense.photography.model.Recommendation;
import com.scenesense.photography.model.Setting;
import com.scenesense.photography.model.SettingRecommendation;
import com.scenesense.photography.model.SettingStatus;
import com.scenesense.photography.model.ShutterFloor;
import com.scenesense.photography.model.ShutterTarget;
import com.scenesense.photography.model.WhiteBalance;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The camera settings recommendation engine (PROJECT-INSTRUCTIONS §3C; TDD §6). Deterministic: the
 * same scene facts, equipment, intent and meter reading always give the same recommendation. It
 * never calls an AI model, and it never infers exposure from the phone image (ADR-0005).
 *
 * <p>Explanations are templated from reason codes. The knowledge base (Phase 6) adds citations.
 */
public final class PhotographyEngine {

  public static final String VERSION = "photography-engine.v1";

  private static final int MAX_ALTERNATIVES = 3;

  /** Alternatives scoring below this share of the best candidate's score aren't worth showing. */
  private static final double MIN_RELATIVE_SCORE = 0.6;

  /** One stop, in thirds. */
  private static final int MIN_APERTURE_DIFFERENCE = 3;

  private final IntentCatalog intents;
  private final PhotographyHeuristics heuristics;
  private final ExposurePlanner planner;

  public PhotographyEngine(IntentCatalog intents, PhotographyHeuristics heuristics) {
    this.intents = intents;
    this.heuristics = heuristics;
    this.planner = new ExposurePlanner(heuristics);
  }

  public Recommendation recommend(RecommendationRequest request) {
    IntentProfile intent =
        request.intent() == null ? intents.defaultProfile() : intents.get(request.intent());
    ShotConditions scene = SceneFactsAdapter.adapt(request.facts());
    // An intent may plan for more movement than the frame shows (animals, sudden action).
    Motion assumed = intent.assumedMinimumMotion();
    boolean motionAssumedByIntent = assumed != null && scene.motion().compareTo(assumed) < 0;
    if (motionAssumedByIntent) {
      scene = scene.withMotion(assumed);
    }
    Priorities priorities = adaptPriorities(intent, scene);
    ResolvedEquipment gear =
        ResolvedEquipment.resolve(request.equipment(), request.focalLengthMm(), heuristics);
    ExposurePlan plan = planner.plan(intent, scene, gear);
    MeterReading reading = request.meterReading();
    ExposureSolution solution =
        reading == null
            ? null
            : intent.blurIntent()
                ? ExposureSolver.solveForBlur(reading, plan, gear)
                : ExposureSolver.solve(reading, intent, plan, gear);

    var builder = new Builder(intent, scene, gear, plan, solution, motionAssumedByIntent);
    List<SettingRecommendation> settings =
        List.of(
            builder.shootingMode(),
            builder.aperture(),
            builder.shutter(),
            builder.iso(),
            builder.focusMode(),
            builder.focusArea(),
            builder.metering(),
            builder.whiteBalance(),
            builder.compensation());
    List<Notice> advice = builder.equipmentAdvice();
    List<Alternative> alternatives =
        intent.blurIntent()
            ? builder.blurAlternatives()
            : reading == null
                ? builder.stopAlternatives()
                : rankedAlternatives(reading, intent, priorities, plan, gear, solution);

    MeteredExposure metered =
        reading == null
            ? null
            : new MeteredExposure(
                reading.aperture().label(),
                reading.shutter().label(),
                reading.iso().label(),
                round2(
                    ExposureMath.ev100(
                        reading.aperture().exact(),
                        reading.shutter().exact(),
                        reading.iso().exact())));

    return new Recommendation(
        VERSION,
        intent.intentId(),
        intent.version(),
        heuristics.version(),
        priorities,
        settings,
        builder.shutterFloor(),
        builder.shutterTarget(),
        metered,
        builder.warnings,
        builder.assumptions(),
        advice,
        alternatives);
  }

  static Priorities adaptPriorities(IntentProfile intent, ShotConditions scene) {
    Map<Priority, Double> multipliers = new EnumMap<>(Priority.class);
    for (var rule : intent.adaptiveRules()) {
      if (applies(rule.condition(), scene)) {
        rule.multiply()
            .forEach((priority, factor) -> multipliers.merge(priority, factor, (a, b) -> a * b));
      }
    }
    return multipliers.isEmpty() ? intent.priorities() : intent.priorities().adjusted(multipliers);
  }

  private static boolean applies(Condition condition, ShotConditions scene) {
    return switch (condition) {
      case MOVING_SUBJECT -> scene.moving();
      case DEPTH_SCENE -> scene.depthScene();
      case LOW_LIGHT -> scene.lowLight();
      case HIGH_DYNAMIC_RANGE -> scene.highDynamicRange();
    };
  }

  /** Whether the scene is one the intent is meant for (CREATIVE-INTENTS §2 E6). */
  static boolean fits(IntentProfile intent, ShotConditions scene) {
    return intent.sceneFit() == null
        || intent.sceneFit().anyOf().stream().anyMatch(c -> holds(c, scene));
  }

  private static boolean holds(FitCondition condition, ShotConditions scene) {
    boolean landscape =
        EnumSet.of(SceneCategory.LANDSCAPE, SceneCategory.CITYSCAPE, SceneCategory.ARCHITECTURE)
            .contains(scene.category());
    return switch (condition) {
      case LANDSCAPE_SCENE -> landscape;
      case PERSON_SUBJECT ->
          EnumSet.of(SubjectKind.PERSON, SubjectKind.PEOPLE).contains(scene.subjectKind())
              || EnumSet.of(SceneCategory.PORTRAIT, SceneCategory.GROUP).contains(scene.category());
      case ANIMAL_SUBJECT ->
          EnumSet.of(SubjectKind.ANIMAL, SubjectKind.BIRD).contains(scene.subjectKind())
              || EnumSet.of(SceneCategory.WILDLIFE, SceneCategory.PET).contains(scene.category());
      case LOW_LIGHT -> scene.lowLight();
      case MOVING_SUBJECT -> scene.reportedMotion() != Motion.STATIONARY;
      case NEAR_SUBJECT ->
          !landscape && scene.distance() != Distance.FAR && scene.distance() != Distance.VERY_FAR;
    };
  }

  private static List<Alternative> rankedAlternatives(
      MeterReading reading,
      IntentProfile intent,
      Priorities priorities,
      ExposurePlan plan,
      ResolvedEquipment gear,
      ExposureSolution primary) {
    // On a tripod the hand-holding limit no longer applies; only the subject's own limit does.
    Stop floor = bindingFloor(plan, primary);
    List<Ranking.Candidate> ranked =
        Ranking.rank(reading.ev100Thirds(), priorities, floor, plan, gear);
    if (ranked.isEmpty()) {
      return List.of();
    }
    double minimumScore = ranked.getFirst().score() * MIN_RELATIVE_SCORE;
    List<Alternative> result = new ArrayList<>();
    List<Stop> chosen = new ArrayList<>();
    for (var candidate : ranked) {
      if (result.size() == MAX_ALTERNATIVES || candidate.score() < minimumScore) {
        break;
      }
      // An intent about detail never suggests an aperture that diffraction softens.
      if (intent.apertureStrategy() == ApertureStrategy.LENS_SWEET_SPOT
          && candidate.aperture().compareTo(gear.diffractionCap()) > 0) {
        continue;
      }
      // Alternatives must differ meaningfully: at least a stop of aperture from the primary and
      // from each other. A third of a stop either way is the same photograph.
      int fromPrimary = Math.abs(candidate.aperture().index() - primary.aperture().index());
      boolean closeToChosen =
          chosen.stream()
              .anyMatch(a ->
                  Math.abs(a.index() - candidate.aperture().index()) < MIN_APERTURE_DIFFERENCE);
      if (fromPrimary < MIN_APERTURE_DIFFERENCE || closeToChosen) {
        continue;
      }
      chosen.add(candidate.aperture());
      result.add(
          new Alternative(
              "RANKED_EQUIVALENT",
              "Equivalent exposure",
              candidate.display(),
              tradeOff(candidate, primary, floor, plan, gear),
              round2(candidate.score())));
    }
    return result;
  }

  static Stop bindingFloor(ExposurePlan plan, ExposureSolution solution) {
    return solution.tripodRequired() ? plan.motionFloor() : plan.floor();
  }

  private static String tradeOff(
      Ranking.Candidate c,
      ExposureSolution primary,
      Stop floor,
      ExposurePlan plan,
      ResolvedEquipment gear) {
    List<String> parts = new ArrayList<>();
    int aperture = c.aperture().index() - primary.aperture().index();
    if (aperture > 0) {
      parts.add("more depth of field");
    } else if (aperture < 0) {
      parts.add("less depth of field");
    }
    int iso = c.iso().index() - primary.iso().index();
    if (iso > 0) {
      parts.add("more noise");
    } else if (iso < 0) {
      parts.add("less noise");
    }
    if (c.aperture().compareTo(gear.diffractionCap()) > 0) {
      parts.add("some softening from diffraction");
    }
    if (floor != null && c.shutter().compareTo(floor) < 0) {
      boolean subjectLimited = primary.tripodRequired() || plan.floorFromMotion();
      parts.add(
          subjectLimited
              ? "slower than the %s the subject needs".formatted(floor.display())
              : "needs a tripod (slower than %s)".formatted(floor.display()));
    } else if (c.shutter().compareTo(primary.shutter()) > 0) {
      parts.add("faster shutter speed");
    }
    return parts.isEmpty()
        ? "Same exposure, similar result."
        : capitalise(String.join(", ", parts)) + ".";
  }

  private static double round2(double value) {
    return Math.round(value * 100) / 100.0;
  }

  /** "a", "a and b", "a, b and c". */
  static String joinLabels(List<String> labels) {
    if (labels.size() <= 1) {
      return String.join("", labels);
    }
    return String.join(", ", labels.subList(0, labels.size() - 1)) + " and " + labels.getLast();
  }

  private static String capitalise(String text) {
    return text.isEmpty() ? text : Character.toUpperCase(text.charAt(0)) + text.substring(1);
  }

  /** Builds the settings for one recommendation; collects warnings as it goes. */
  private final class Builder {

    private final IntentProfile intent;
    private final ShotConditions scene;
    private final ResolvedEquipment gear;
    private final ExposurePlan plan;
    private final ExposureSolution solution;
    private final CameraSpec camera;
    private final Set<EvidenceSource> equipment;
    private final boolean motionAssumedByIntent;
    private final List<Notice> warnings = new ArrayList<>();

    Builder(
        IntentProfile intent,
        ShotConditions scene,
        ResolvedEquipment gear,
        ExposurePlan plan,
        ExposureSolution solution,
        boolean motionAssumedByIntent) {
      this.intent = intent;
      this.motionAssumedByIntent = motionAssumedByIntent;
      this.scene = scene;
      this.gear = gear;
      this.plan = plan;
      this.solution = solution;
      this.camera = gear.profile().camera();
      this.equipment = gear.equipmentEvidence();
      collectWarnings();
    }

    private boolean maxSharpness() {
      return intent.apertureStrategy() == ApertureStrategy.LENS_SWEET_SPOT;
    }

    private void collectWarnings() {
      if (!scene.imageUsable()) {
        warnings.add(
            new Notice(
                "IMAGE_NOT_USABLE",
                "The captured frame was hard to analyse, so the scene details these settings are based on may be wrong. Capture again if you can."));
      }
      if (plan.floorBeyondCamera()) {
        warnings.add(
            new Notice(
                "MOTION_FASTER_THAN_CAMERA",
                "The subject needs a faster shutter speed (%s) than this camera's fastest (%s); some motion blur is likely."
                    .formatted(plan.floor().display(), gear.fastestShutter().display())));
      }
      if (solution == null) {
        return;
      }
      if (solution.floorUnreachable()) {
        warnings.add(
            new Notice(
                "MOTION_BLUR_LIKELY",
                "Even at the widest aperture and the highest ISO, the shutter speed (%s) is slower than the %s the subject needs. Expect %s, or add light."
                    .formatted(
                        solution.shutter().display(),
                        subjectFloor().display(),
                        plan.subjectLimit() == SubjectLimit.STAR_TRAILS
                            ? "stars to trail"
                            : "motion blur")));
      } else if (solution.isoAboveIntentCeiling()) {
        warnings.add(
            new Notice(
                "HIGH_ISO_FOR_MOTION",
                "ISO is above this intent's usual limit so %s. Expect visible noise; a sharp, noisy photograph is usually better than a blurred one."
                    .formatted(
                        switch (plan.subjectLimit()) {
                          case STAR_TRAILS -> "the stars stay points of light";
                          case STILL_LIVING_SUBJECT -> "small movements of the subject don't blur";
                          case MOVEMENT -> "the moving subject stays sharp";
                          case null -> "the subject stays sharp";
                        })));
      }
      if (solution.tripodRequired()) {
        warnings.add(
            new Notice(
                "TRIPOD_REQUIRED",
                "At %s the photograph will blur if hand-held. Use a tripod or a steady support."
                    .formatted(solution.shutter().display())));
      }
      if (solution.ndFilterStops() > 0) {
        warnings.add(new Notice("ND_FILTER_NEEDED", ndWarning()));
      }
      Double electronic = gear.profile().details().electronicFastestShutterSeconds();
      if (electronic != null
          && Stop.nearestShutter(electronic).compareTo(gear.fastestShutter()) > 0
          && (plan.floorBeyondCamera() || solution.exposureShortfallThirds() > 0)) {
        warnings.add(
            new Notice(
                "ELECTRONIC_SHUTTER_AVAILABLE",
                "These settings use the mechanical shutter, which stops at %s. The camera's electronic shutter goes to %s, but moving subjects can look distorted with it and it may band under artificial light."
                    .formatted(
                        gear.fastestShutter().display(),
                        Stop.nearestShutter(electronic).display())));
      }
      if (solution.exposureShortfallThirds() > 0) {
        warnings.add(
            new Notice(
                "TOO_BRIGHT_FOR_EQUIPMENT",
                "The scene is %s too bright for these settings even at the fastest shutter speed. Use a neutral density filter, or accept a narrower aperture."
                    .formatted(stops(solution.exposureShortfallThirds()))));
      } else if (solution.exposureShortfallThirds() < 0) {
        warnings.add(
            new Notice(
                "TOO_DARK_FOR_EQUIPMENT",
                "The scene needs %s more exposure than the camera's slowest timed shutter speed gives. Use Bulb mode on a tripod, or add light."
                    .formatted(stops(-solution.exposureShortfallThirds()))));
      }
    }

    List<Notice> assumptions() {
      List<Notice> notes = new ArrayList<>();
      boolean fits = fits(intent, scene);
      if (!fits) {
        notes.add(new Notice("INTENT_SCENE_MISMATCH", intent.sceneFit().notice()));
      }
      if (gear.focalLengthAssumed()) {
        notes.add(
            new Notice(
                "FOCAL_LENGTH_ASSUMED",
                "No focal length was given, so %s (the lens's longest) is assumed: the hardest case for hand-holding and, on a variable-aperture zoom, the narrowest maximum aperture. Tell SceneSense the focal length you'll use for a closer recommendation."
                    .formatted(mm(gear.focalLengthMm()))));
      }
      if (gear.variableApertureAssumed()) {
        notes.add(
            new Notice(
                "VARIABLE_APERTURE_ASSUMED",
                "Between the ends of this zoom, the maximum aperture is taken as the long-end value (%s), because manufacturers don't publish the values in between. Your camera may allow slightly wider."
                    .formatted(gear.maximumAperture().display())));
      }
      if (motionAssumedByIntent) {
        if (fits) {
          notes.add(
              new Notice(
                  "INTENT_ASSUMES_MOVEMENT",
                  "%s plans for at least %s movement whatever the frame shows, so a sudden movement doesn't blur the photograph."
                      .formatted(intent.name(), scene.motion().name().toLowerCase())));
        }
      } else if (scene.motionRaised()) {
        notes.add(
            new Notice(
                "MOVEMENT_ASSUMED_FASTER",
                "The subject's movement was uncertain, so the shutter speed allows for faster movement than reported. A slightly faster shutter speed costs a little ISO; a too-slow one ruins the photograph."));
      }
      if (!gear.stabilisationKnown()) {
        notes.add(
            new Notice(
                "STABILISATION_UNKNOWN",
                "It isn't known whether this camera or lens is stabilised, so no stabilisation is assumed."));
      }
      SpecSource cameraSource = camera.source();
      SpecSource lensSource = gear.profile().lens().source();
      if (cameraSource == SpecSource.GENERIC || lensSource == SpecSource.GENERIC) {
        notes.add(
            new Notice(
                "GENERIC_EQUIPMENT",
                "These settings use a generic equipment profile. Check the limits against your own camera and lens."));
      }
      if (cameraSource == SpecSource.MOCK || lensSource == SpecSource.MOCK) {
        notes.add(
            new Notice(
                "MOCK_EQUIPMENT", "Example equipment for testing only; not real specifications."));
      }
      if (cameraSource == SpecSource.MANUFACTURER_UNVERIFIED
          || lensSource == SpecSource.MANUFACTURER_UNVERIFIED) {
        notes.add(
            new Notice(
                "UNVERIFIED_EQUIPMENT",
                "This camera or lens comes from manufacturer documentation that hasn't been checked yet. Check the limits against your own equipment."));
      }
      var details = gear.profile().details();
      if (!details.filledFromGeneric().isEmpty()) {
        notes.add(
            new Notice(
                "EQUIPMENT_VALUES_FILLED",
                "The manufacturer doesn't state this camera's %s, so typical values every current camera supports are used instead."
                    .formatted(
                        joinLabels(
                            details.filledFromGeneric().stream()
                                .map(EquipmentDetails.CameraField::label)
                                .toList()))));
      }
      if (details.electronicShutterOnly()) {
        notes.add(
            new Notice(
                "ELECTRONIC_SHUTTER_ONLY",
                "This camera has only an electronic shutter, so every photograph uses it. Fast-moving subjects can look distorted, and it may band under artificial light."));
      }
      if (details.cropMode()) {
        notes.add(
            new Notice(
                "CROP_MODE",
                "This lens is made for a smaller sensor, so the camera crops the frame to fit it. The settings use the cropped format; the photograph has fewer pixels."));
      }
      return notes;
    }

    /** {@code first} plus the equipment's evidence. */
    private Set<EvidenceSource> evidence(EvidenceSource first) {
      EnumSet<EvidenceSource> all = EnumSet.of(first);
      all.addAll(equipment);
      return all;
    }

    /** The subject's own limit, or the overall floor when the subject sets it. */
    private Stop subjectFloor() {
      return plan.motionFloor() != null ? plan.motionFloor() : plan.floor();
    }

    private String subjectReason(Stop limit) {
      return switch (plan.subjectLimit()) {
        case MOVEMENT ->
            "The subject is moving (%s), so slower than %s risks motion blur. Stabilisation doesn't help with subject movement."
                .formatted(scene.motion().name().toLowerCase(), limit.display());
        case STILL_LIVING_SUBJECT ->
            "Even a still person or animal moves slightly, so slower than %s risks blur. Stabilisation doesn't help with subject movement."
                .formatted(limit.display());
        case STAR_TRAILS ->
            "Stars move across the sky: at %s, exposures longer than %s start to show trails."
                .formatted(mm(gear.focalLengthMm()), limit.display());
        case null -> "";
      };
    }

    /** A blur intent's target shutter speed (CREATIVE-INTENTS §2 E5); null for other intents. */
    ShutterTarget shutterTarget() {
      Stop target = plan.shutterTarget();
      if (target == null) {
        return null;
      }
      var blur =
          switch (plan.blurKind()) {
            case PANNING -> intent.blurTargets().panning();
            case FLOWING -> intent.blurTargets().flowing();
            case NIGHT_LIGHTS -> intent.blurTargets().nightLights();
          };
      String how =
          switch (plan.blurKind()) {
            case PANNING ->
                " Follow the subject smoothly through the shot. Slower streaks the background more but makes a sharp subject harder.";
            case FLOWING, NIGHT_LIGHTS ->
                " Slower gives smoother blur and needs a tripod; faster keeps more texture.";
          };
      String limit =
          target.equals(Stop.nearestShutter(blur.seconds()))
              ? ""
              : " This camera's range limits it to %s.".formatted(target.display());
      return new ShutterTarget(
          target.label(),
          target.display(),
          ShutterTarget.Kind.valueOf(plan.blurKind().name()),
          blur.reason() + how + limit);
    }

    private String ndWarning() {
      int n = solution.ndFilterStops();
      String filter =
          "a neutral density filter of %d %s%s"
              .formatted(n, n == 1 ? "stop" : "stops", n <= 20 ? " (ND%d)".formatted(1 << n) : "");
      return intent.blurIntent()
          ? "Too bright for %s even at %s: these settings assume %s on the lens. Without one, the shutter speed must be about %d %s faster, with less blur."
              .formatted(
                  plan.shutterTarget().display(),
                  solution.aperture().display(),
                  filter,
                  n,
                  n == 1 ? "stop" : "stops")
          : "Too bright for %s even at %s: these settings assume %s on the lens. Without one, narrow the aperture by about %d %s, which gives more depth of field."
              .formatted(
                  solution.aperture().display(),
                  gear.fastestShutter().display(),
                  filter,
                  n,
                  n == 1 ? "stop" : "stops");
    }

    ShutterFloor shutterFloor() {
      boolean motion = plan.floorFromMotion();
      Stop tripodLimit = motion ? null : plan.motionFloor();
      String explanation =
          motion
              ? subjectReason(plan.floor())
              : "At %s%s, slower than %s risks blur from camera shake when hand-held%s. A tripod removes this limit."
                  .formatted(
                      mm(gear.focalLengthMm()),
                      gear.cropFactor() == 1.0
                          ? ""
                          : " (%s full-frame equivalent)"
                              .formatted(mm(gear.focalLengthMm() * gear.cropFactor())),
                      plan.floor().display(),
                      stabilisationClause());
      return new ShutterFloor(
          plan.floor().label(),
          plan.floor().display(),
          motion ? ShutterFloor.Cause.SUBJECT_MOTION : ShutterFloor.Cause.CAMERA_SHAKE,
          !motion,
          tripodLimit == null ? null : tripodLimit.display(),
          tripodLimit == null
              ? explanation
              : explanation + " On a tripod: " + subjectReason(tripodLimit));
    }

    private String stabilisationClause() {
      String strict = maxSharpness() ? ", with twice the usual margin for fine detail" : "";
      if (gear.stabilisationCreditStops() > 0) {
        return "%s, allowing %s for stabilisation"
            .formatted(strict, stops((int) Math.round(gear.stabilisationCreditStops() * 3)));
      }
      return strict;
    }

    SettingRecommendation shootingMode() {
      boolean shutterFirst = plan.floorFromMotion() && scene.fastMoving();
      List<ExposureMode> preference =
          shutterFirst
              ? List.of(
                  ExposureMode.SHUTTER_PRIORITY,
                  ExposureMode.MANUAL,
                  ExposureMode.APERTURE_PRIORITY,
                  ExposureMode.PROGRAM)
              : List.of(
                  ExposureMode.APERTURE_PRIORITY,
                  ExposureMode.MANUAL,
                  ExposureMode.PROGRAM,
                  ExposureMode.SHUTTER_PRIORITY);
      ExposureMode preferred = intent.preferences().exposureMode();
      if (preferred != null) {
        List<ExposureMode> withPreferred = new ArrayList<>(List.of(preferred));
        preference.stream().filter(m -> m != preferred).forEach(withPreferred::add);
        preference = withPreferred;
      }
      ExposureMode mode = first(preference, camera.exposureModes());
      boolean intentShutterFirst =
          preferred == ExposureMode.SHUTTER_PRIORITY && mode == ExposureMode.SHUTTER_PRIORITY;
      String reason =
          switch (mode) {
            case APERTURE_PRIORITY ->
                "You set the aperture for the depth of field this photograph needs, and the camera sets the shutter speed from its meter.";
            case SHUTTER_PRIORITY ->
                intentShutterFirst && intent.blurIntent()
                    ? "The shutter speed creates the blur, so you set it, and the camera chooses the aperture."
                    : intentShutterFirst && !scene.fastMoving()
                        ? "Freezing movement depends on the shutter speed, so you set it, and the camera chooses the aperture."
                        : "The subject is moving fast, so the shutter speed matters most. You set it, and the camera chooses the aperture.";
            case MANUAL ->
                "You control aperture, shutter speed and ISO directly. Use the camera's meter to set the exposure.";
            case PROGRAM ->
                "This camera doesn't offer the preferred mode, so the camera chooses aperture and shutter speed; use program shift if it has one.";
          };
      String watch =
          mode == ExposureMode.APERTURE_PRIORITY
              ? "Watch the shutter speed the camera chooses; if it falls below %s, %s."
                  .formatted(
                      plan.floor().display(),
                      intent.prefersTripod() && !plan.floorFromMotion()
                          ? "use a tripod"
                          : "raise ISO")
              : intentShutterFirst && intent.blurIntent()
                  ? "If the camera can't narrow the aperture enough and the exposure is too bright, add a neutral density filter."
                  : "Check the exposure on the histogram after the first shot.";
      return fixed(
          Setting.SHOOTING_MODE,
          mode.name(),
          display(mode),
          evidence(EvidenceSource.SCENE_INFERENCE),
          new Explanation(
              reason,
              "Consistent results while you concentrate on the subject.",
              "The camera's meter can be fooled by very bright or dark scenes.",
              watch));
    }

    SettingRecommendation aperture() {
      Stop aperture = solution != null ? solution.aperture() : plan.aperture();
      String reason;
      if (maxSharpness() && scene.fastMoving()) {
        reason =
            "One stop narrower than the widest aperture is sharper than wide open, while keeping the shutter speed fast enough for the moving subject.";
      } else if (maxSharpness() && plan.apertureLimitedByDiffraction()) {
        reason =
            "Most lenses are sharpest about two stops narrower than their widest aperture (%s here), but narrower than %s diffraction softens fine detail on this sensor, so %s is the sharpest setting."
                .formatted(
                    gear.maximumAperture().display(),
                    gear.diffractionCap().display(),
                    aperture.display());
      } else if (maxSharpness()) {
        reason =
            "Most lenses are sharpest about two stops narrower than their widest aperture, and %s also gives the depth this scene needs."
                .formatted(aperture.display());
      } else if (intent.apertureReason() != null) {
        reason = intent.apertureReason();
        if (intent.apertureStrategy() == ApertureStrategy.INTENT_TARGET
            && plan.intendedAperture().compareTo(gear.maximumAperture()) < 0) {
          reason +=
              " This lens opens only to %s here, so that's the closest."
                  .formatted(gear.maximumAperture().display());
        }
      } else {
        reason = heuristics.sceneApertureTargets().get(scene.category()).reason();
      }
      if (plan.apertureLimitedByDiffraction() && !maxSharpness()) {
        reason +=
            " Narrower than %s, diffraction would soften fine detail on this sensor."
                .formatted(gear.diffractionCap().display());
      }
      if (solution != null && solution.apertureOpenedForShutter()) {
        reason +=
            " It was opened from %s to reach the shutter speed the photograph needs."
                .formatted(plan.aperture().display());
      }
      if (solution != null && solution.ndFilterStops() > 0 && !intent.blurIntent()) {
        reason +=
            " It stays at %s in this bright light, with a neutral density filter of %s."
                .formatted(aperture.display(), stops(solution.ndFilterStops() * 3));
      }
      if (solution != null && intent.blurIntent() && aperture.compareTo(plan.aperture()) > 0) {
        reason +=
            " Narrowed from %s to let in less light for the slow shutter speed."
                .formatted(plan.aperture().display());
      }
      boolean wide = aperture.compareTo(Stop.nearestAperture(4)) <= 0;
      return fixed(
          Setting.APERTURE,
          aperture.label(),
          aperture.display(),
          evidence(EvidenceSource.SCENE_INFERENCE),
          new Explanation(
              reason,
              wide
                  ? "A softly blurred background that separates the subject."
                  : "Good depth of field across the subject and much of the scene.",
              wide
                  ? "Less depth of field: focus must be accurate."
                  : "Less light reaches the sensor, so the shutter speed is slower or ISO higher.",
              "For more depth, close the aperture; for a blurrier background or more light, open it towards %s."
                  .formatted(gear.maximumAperture().display())));
    }

    SettingRecommendation shutter() {
      if (solution == null && intent.blurIntent()) {
        return new SettingRecommendation(
            Setting.SHUTTER_SPEED,
            SettingStatus.REQUIRES_METERING,
            EnumSet.of(EvidenceSource.SCENE_INFERENCE),
            null,
            "Set from your camera's meter",
            null,
            null,
            new Explanation(
                "A phone image can't measure the light your camera will receive, so SceneSense doesn't guess a shutter speed. For this effect, aim for about %s (the shutter target); your meter reading shows whether that needs a neutral density filter."
                    .formatted(plan.shutterTarget().display()),
                "Movement shown as blur, with the still parts sharp.",
                "A slow shutter speed lets in a lot of light: in daylight it usually needs a neutral density filter.",
                "Enter your camera's meter reading to get exact settings."));
      }
      if (solution == null) {
        return new SettingRecommendation(
            Setting.SHUTTER_SPEED,
            SettingStatus.REQUIRES_METERING,
            EnumSet.of(EvidenceSource.SCENE_INFERENCE),
            null,
            "Set from your camera's meter",
            null,
            null,
            new Explanation(
                "A phone image can't measure the light your camera will receive, so SceneSense doesn't guess a shutter speed. It does know the slowest speed that avoids blur (the shutter floor).",
                "A correctly exposed photograph once you meter on your camera.",
                "If the meter asks for a speed slower than the floor, ISO must rise or a tripod is needed.",
                "Enter your camera's meter reading to get exact settings."));
      }
      Stop shutter = solution.shutter();
      boolean unsupported = solution.exposureShortfallThirds() != 0;
      String reason =
          "Solved from your meter reading so the exposure matches it, at no slower than %s."
              .formatted(plan.floor().display());
      if (solution.tripodRequired()) {
        reason =
            "Solved from your meter reading. It's slower than the hand-holding limit (%s), so use a tripod."
                .formatted(plan.shakeFloor().display());
      }
      if (intent.blurIntent()) {
        return blurShutter(shutter, unsupported);
      }
      if (solution.ndFilterStops() > 0) {
        reason +=
            " With a neutral density filter of %s on the lens."
                .formatted(stops(solution.ndFilterStops() * 3));
      }
      return new SettingRecommendation(
          Setting.SHUTTER_SPEED,
          unsupported ? SettingStatus.UNSUPPORTED_BY_EQUIPMENT : SettingStatus.FIXED,
          evidence(EvidenceSource.USER_METER_READING),
          shutter.label(),
          shutter.display(),
          null,
          null,
          new Explanation(
              reason,
              plan.floorFromMotion()
                  ? "The moving subject is frozen."
                  : "No blur from camera shake.",
              "A faster shutter speed would need a wider aperture or a higher ISO.",
              "If the photograph is blurred, choose a faster shutter speed and raise ISO by the same number of stops."));
    }

    private SettingRecommendation blurShutter(Stop shutter, boolean unsupported) {
      Stop target = plan.shutterTarget();
      String reason;
      if (solution.ndFilterStops() > 0) {
        reason =
            "Set for the effect: about %s, with a neutral density filter of %s on the lens, and aperture and ISO solved from your meter reading."
                .formatted(target.display(), stops(solution.ndFilterStops() * 3));
      } else if (shutter.compareTo(target) < 0) {
        reason =
            plan.blurKind() == BlurKind.PANNING
                ? "Slower than the %s target: even at the widest aperture and the intent's ISO limit, the light allows no faster. The subject will blur more."
                    .formatted(target.display())
                : "Slower than the %s target because the light is low, which only adds blur."
                    .formatted(target.display());
      } else {
        reason =
            "Set for the effect: %s, with aperture and ISO solved from your meter reading."
                .formatted(target.display());
      }
      if (solution.tripodRequired()) {
        reason += " Use a tripod: hand-held, the whole frame would blur.";
      }
      return new SettingRecommendation(
          Setting.SHUTTER_SPEED,
          unsupported ? SettingStatus.UNSUPPORTED_BY_EQUIPMENT : SettingStatus.FIXED,
          evidence(EvidenceSource.USER_METER_READING),
          shutter.label(),
          shutter.display(),
          null,
          null,
          new Explanation(
              reason,
              plan.blurKind() == BlurKind.PANNING
                  ? "The background streaks while the subject you follow stays fairly sharp."
                  : "Moving parts blur while the still parts stay sharp.",
              "A slower shutter speed blurs more and needs less light.",
              "For more blur, choose a slower speed and narrow the aperture (or add a stronger filter) by the same number of stops."));
    }

    SettingRecommendation iso() {
      if (solution == null) {
        boolean range = plan.isoCeiling().compareTo(gear.baseIso()) > 0;
        String reason =
            maxSharpness() && !scene.moving()
                ? "Base ISO gives the least noise and the most dynamic range, which is where fine detail is kept."
                : "Start at the base ISO and raise it only if the shutter speed would fall below %s."
                    .formatted(plan.floor().display());
        Explanation explanation =
            new Explanation(
                reason,
                "Clean images with good dynamic range.",
                "Higher ISO allows faster shutter speeds but adds noise.",
                range
                    ? "Go up to %s before accepting a slower shutter speed%s."
                        .formatted(
                            plan.isoCeiling().display(),
                            intent.prefersTripod() ? " or using a tripod" : "")
                    : "If the shutter speed is too slow, use a tripod rather than raising ISO.");
        if (!range) {
          return fixed(
              Setting.ISO,
              gear.baseIso().label(),
              gear.baseIso().display(),
              evidence(EvidenceSource.SCENE_INFERENCE),
              explanation);
        }
        return new SettingRecommendation(
            Setting.ISO,
            SettingStatus.RANGE,
            evidence(EvidenceSource.SCENE_INFERENCE),
            null,
            "ISO %s–%s".formatted(gear.baseIso().label(), plan.isoCeiling().label()),
            gear.baseIso().label(),
            plan.isoCeiling().label(),
            explanation);
      }
      Stop iso = solution.iso();
      return fixed(
          Setting.ISO,
          iso.label(),
          iso.display(),
          evidence(EvidenceSource.USER_METER_READING),
          new Explanation(
              iso.equals(gear.baseIso())
                  ? "Base ISO: the meter reading allows it without a slow shutter speed."
                  : "Raised from base ISO so the shutter speed stays at %s or faster."
                      .formatted(plan.floor().display()),
              iso.equals(gear.baseIso())
                  ? "The cleanest image this camera can produce."
                  : "Some noise, in exchange for a sharp photograph.",
              "Each stop of ISO above base adds noise and costs some dynamic range.",
              "If there's light to spare, lower ISO and use a slower shutter speed, staying at or above %s."
                  .formatted(plan.floor().display())));
    }

    SettingRecommendation focusMode() {
      FocusMode preferred = intent.preferences().focusMode();
      FocusMode wanted =
          preferred != null ? preferred : scene.moving() ? FocusMode.CONTINUOUS : FocusMode.SINGLE;
      FocusMode mode =
          camera.focusModes().contains(wanted)
              ? wanted
              : first(
                  List.of(FocusMode.SINGLE, FocusMode.CONTINUOUS, FocusMode.MANUAL),
                  camera.focusModes());
      String reason =
          mode == FocusMode.CONTINUOUS
              ? scene.moving() && !motionAssumedByIntent
                  ? "The subject is moving, so the camera keeps adjusting focus while you half-press the shutter."
                  : "Movement can start at any moment, so the camera keeps adjusting focus while you half-press the shutter."
              : mode == FocusMode.SINGLE
                  ? "The subject is still, so focus once and recompose if needed."
                  : "This camera focuses manually; use magnified live view to check focus.";
      return fixed(
          Setting.FOCUS_MODE,
          mode.name(),
          display(mode),
          evidence(EvidenceSource.SCENE_INFERENCE),
          new Explanation(
              reason,
              "Focus that stays on the subject.",
              mode == FocusMode.CONTINUOUS
                  ? "The camera may hunt if the subject is low in contrast."
                  : "If the subject moves after focusing, it will be soft.",
              mode == FocusMode.SINGLE
                  ? "Switch to continuous focus if the subject starts moving."
                  : "Switch to single focus for a still subject."));
    }

    SettingRecommendation focusArea() {
      List<FocusArea> preference = new ArrayList<>();
      switch (scene.subjectKind()) {
        case PERSON, PEOPLE -> preference.add(FocusArea.FACE_EYE_DETECTION);
        case ANIMAL, BIRD -> preference.add(FocusArea.ANIMAL_DETECTION);
        default -> {}
      }
      preference.addAll(intent.preferences().focusAreas());
      if (scene.fastMoving()) {
        preference.add(FocusArea.TRACKING);
        preference.add(FocusArea.ZONE);
      }
      if (scene.category() == SceneCategory.GROUP) {
        preference.add(FocusArea.ZONE);
        preference.add(FocusArea.WIDE);
      }
      preference.add(FocusArea.SINGLE_POINT);
      preference.add(FocusArea.ZONE);
      preference.add(FocusArea.WIDE);
      FocusArea area = first(preference, camera.focusAreas());
      String reason =
          switch (area) {
            case FACE_EYE_DETECTION ->
                "Eye detection keeps focus on the nearest eye, which is where viewers look first.";
            case ANIMAL_DETECTION -> "Animal detection finds and follows the animal's eye.";
            case TRACKING -> "Tracking follows the subject across the frame.";
            case ZONE ->
                "A zone covers the subject without needing to place a single point precisely.";
            case WIDE -> "The camera chooses from all its focus points.";
            case SINGLE_POINT ->
                scene.depthScene()
                    ? "Place a single point about a third of the way into the scene for the most depth of field."
                    : "A single point lets you choose exactly what is sharp.";
          };
      return fixed(
          Setting.FOCUS_AREA,
          area.name(),
          display(area),
          evidence(EvidenceSource.SCENE_INFERENCE),
          new Explanation(
              reason,
              "Focus lands where it matters.",
              "Automatic areas can pick the wrong subject in a busy scene.",
              area == FocusArea.SINGLE_POINT
                  ? "Move the point to the part of the scene that must be sharpest."
                  : "If focus lands on the wrong thing, switch to a single point."));
    }

    SettingRecommendation metering() {
      List<MeteringMode> preference = new ArrayList<>();
      if (scene.backlitSubject()) {
        preference.add(MeteringMode.SPOT);
        preference.add(MeteringMode.CENTRE_WEIGHTED);
      } else if (scene.highDynamicRange()) {
        preference.add(MeteringMode.HIGHLIGHT_WEIGHTED);
      }
      preference.add(MeteringMode.EVALUATIVE);
      preference.add(MeteringMode.CENTRE_WEIGHTED);
      preference.add(MeteringMode.SPOT);
      MeteringMode mode = first(preference, camera.meteringModes());
      // The reason describes the mode actually chosen, which may be a fallback.
      String reason =
          switch (mode) {
            case SPOT, CENTRE_WEIGHTED ->
                scene.backlitSubject()
                    ? "The subject is backlit; metering on the subject stops the bright background from making it too dark."
                    : "This camera's closest available mode; meter on a mid-tone area.";
            case HIGHLIGHT_WEIGHTED ->
                "High contrast: highlight-weighted metering protects the highlights, which can't be recovered once clipped.";
            case EVALUATIVE ->
                scene.backlitSubject() || scene.highDynamicRange()
                    ? "High contrast: the camera meters the whole frame. Watch the highlights on the histogram, because the meter may let bright areas clip."
                    : "The scene's light is even enough for the camera to meter the whole frame.";
          };
      return fixed(
          Setting.METERING,
          mode.name(),
          display(mode),
          evidence(EvidenceSource.SCENE_INFERENCE),
          new Explanation(
              reason,
              "An exposure suited to the subject.",
              "No metering mode is right for every frame.",
              "Check the histogram; adjust exposure compensation if needed."));
    }

    SettingRecommendation whiteBalance() {
      WhiteBalance wb;
      String reason;
      if (scene.challenges().contains(Challenge.MIXED_COLOUR_TEMPERATURE)
          || scene.lightSource() == LightSource.MIXED) {
        wb = WhiteBalance.AUTO;
        reason =
            "Mixed light sources: auto white balance handles them better than a single preset.";
      } else {
        wb =
            switch (scene.lightSource()) {
              case DIRECT_SUN, GOLDEN_HOUR -> WhiteBalance.DAYLIGHT;
              case OVERCAST -> WhiteBalance.CLOUDY;
              case OPEN_SHADE -> WhiteBalance.SHADE;
              default -> WhiteBalance.AUTO;
            };
        reason =
            switch (wb) {
              case DAYLIGHT ->
                  scene.lightSource() == LightSource.GOLDEN_HOUR
                      ? "Daylight keeps the warm colour of low sun, which auto white balance may neutralise."
                      : "Daylight matches direct sun and keeps colour consistent between shots.";
              case CLOUDY -> "Cloudy warms the cool light of an overcast sky slightly.";
              case SHADE -> "Shade corrects the blue cast of open shade.";
              default -> "Auto white balance suits this light.";
            };
      }
      return fixed(
          Setting.WHITE_BALANCE,
          wb.name(),
          display(wb),
          EnumSet.of(EvidenceSource.SCENE_INFERENCE),
          new Explanation(
              reason,
              "Natural-looking colour.",
              "A preset can look wrong if the light changes.",
              camera.supportsRaw()
                  ? "Shoot RAW to correct white balance afterwards without loss."
                  : "Adjust the preset if colours look too warm or too cool."));
    }

    SettingRecommendation compensation() {
      CompensationDirection direction =
          scene.backlitSubject()
              ? CompensationDirection.INCREASE_FOR_SUBJECT
              : scene.highDynamicRange()
                  ? CompensationDirection.REDUCE_IF_HIGHLIGHTS_CLIP
                  : CompensationDirection.NONE;
      String advice =
          switch (direction) {
            case NONE -> "Start with none; adjust only if the histogram shows clipping.";
            case REDUCE_IF_HIGHLIGHTS_CLIP -> "Start with none; reduce it if the highlights clip.";
            case INCREASE_FOR_SUBJECT -> "Start with none; increase it if the subject is too dark.";
          };
      String reason =
          switch (direction) {
            case NONE -> "The meter should handle this scene without correction.";
            case REDUCE_IF_HIGHLIGHTS_CLIP ->
                "Bright areas may clip; their detail can't be recovered later.";
            case INCREASE_FOR_SUBJECT ->
                "A bright background can make the camera underexpose the subject.";
          };
      Explanation explanation =
          new Explanation(
              reason
                  + " How much depends on your camera's meter, which a phone image can't predict.",
              "Highlights and subject both well exposed.",
              "Adding compensation risks clipping highlights; reducing it adds noise in the shadows.",
              advice);
      if (solution == null) {
        return new SettingRecommendation(
            Setting.EXPOSURE_COMPENSATION,
            SettingStatus.REQUIRES_METERING,
            EnumSet.of(EvidenceSource.SCENE_INFERENCE),
            null,
            advice,
            null,
            null,
            explanation);
      }
      return fixed(
          Setting.EXPOSURE_COMPENSATION,
          "0",
          "0 EV (as metered)",
          EnumSet.of(EvidenceSource.USER_METER_READING),
          explanation);
    }

    List<Notice> equipmentAdvice() {
      List<Notice> advice = new ArrayList<>();
      boolean stationary = !scene.moving();
      boolean tripod =
          (solution != null && solution.tripodRequired())
              || plan.subjectLimit() == SubjectLimit.STAR_TRAILS
              || (intent.prefersTripod() && stationary)
              || (intent.blurIntent() && plan.blurKind() != BlurKind.PANNING)
              || (solution == null
                  && !plan.floorFromMotion()
                  && plan.floor().compareTo(Stop.nearestShutter(1 / 30.0)) <= 0
                  && scene.lowLight());
      if (tripod) {
        advice.add(
            new Notice(
                "TRIPOD",
                maxSharpness()
                    ? "Use a tripod, with a remote release or the 2-second self-timer, so pressing the shutter doesn't shake the camera. Some stabilisation systems should be turned off on a tripod; check your camera's manual."
                    : "Use a tripod or a steady support for slow shutter speeds."));
      }
      if (solution != null && solution.exposureShortfallThirds() > 0) {
        advice.add(
            new Notice(
                "ND_FILTER",
                "A neutral density filter of at least %s lets you keep this aperture in bright light."
                    .formatted(stops(solution.exposureShortfallThirds()))));
      }
      if (solution != null && solution.ndFilterStops() > 0) {
        int n = solution.ndFilterStops();
        advice.add(
            new Notice(
                "ND_FILTER",
                "Fit a neutral density filter of %s%s. Variable ND filters cover several strengths in one."
                    .formatted(stops(n * 3), n <= 20 ? " (ND%d)".formatted(1 << n) : "")));
      }
      if (solution == null
          && intent.whenTooBright() != WhenTooBright.STOP_DOWN
          && !scene.lowLight()) {
        advice.add(
            new Notice(
                "ND_FILTER_MAY_BE_NEEDED",
                intent.blurIntent()
                    ? "In daylight, a shutter speed as slow as %s usually needs a neutral density filter. Enter your meter reading and SceneSense works out how strong."
                        .formatted(plan.shutterTarget().display())
                    : "In bright light, %s may need a faster shutter speed than this camera's %s. Enter your meter reading to see whether a neutral density filter is needed to keep it."
                        .formatted(plan.aperture().display(), gear.fastestShutter().display())));
      }
      if (scene.highDynamicRange() && camera.supportsBracketing() && stationary) {
        advice.add(
            new Notice(
                "BRACKETING",
                "Exposure bracketing captures the full range of a high-contrast scene for merging later."));
      }
      if (scene.challenges().contains(Challenge.BACKLIGHT)
          || scene.lightSource() == LightSource.DIRECT_SUN) {
        advice.add(
            new Notice("LENS_HOOD", "A lens hood reduces flare from bright light near the frame."));
      }
      if (maxSharpness() && scene.category() == SceneCategory.MACRO_CLOSE_UP) {
        advice.add(
            new Notice(
                "FOCUS_STACKING",
                "At close range even a narrow aperture gives little depth; focus stacking can make the whole subject sharp."));
      }
      for (var note : intent.advice()) {
        advice.add(new Notice(note.code(), note.message()));
      }
      if (camera.supportsRaw()) {
        advice.add(new Notice("RAW", "Shoot RAW for the most detail and latitude in editing."));
      }
      return advice;
    }

    /** More and less blur, one stop either side (CREATIVE-INTENTS §3.7). */
    List<Alternative> blurAlternatives() {
      List<Alternative> alternatives = new ArrayList<>();
      Stop shutter = solution != null ? solution.shutter() : plan.shutterTarget();
      Stop slower = shutter.plus(-3);
      Stop faster = shutter.plus(3);
      if (slower.compareTo(gear.slowestShutter()) >= 0) {
        String settings = slower.display();
        if (solution != null) {
          Stop narrower = solution.aperture().plus(3);
          int narrowest = Math.min(gear.minimumAperture().index(), gear.diffractionCap().index());
          settings =
              narrower.index() <= narrowest
                  ? "%s · %s · %s"
                      .formatted(narrower.display(), slower.display(), solution.iso().display())
                  : "%s · %s · %s, with a filter one stop stronger"
                      .formatted(
                          solution.aperture().display(),
                          slower.display(),
                          solution.iso().display());
        }
        alternatives.add(
            new Alternative(
                "MORE_BLUR",
                "Stronger blur",
                settings,
                "Smoother movement; needs one stop less light: a narrower aperture or a stronger neutral density filter.",
                null));
      }
      if (faster.compareTo(gear.fastestShutter()) <= 0) {
        String settings = faster.display();
        boolean possible = true;
        if (solution != null) {
          Stop wider = solution.aperture().plus(-3);
          Stop higherIso = solution.iso().plus(3);
          if (solution.ndFilterStops() > 0) {
            settings =
                "%s · %s · %s, with a filter one stop weaker"
                    .formatted(
                        solution.aperture().display(), faster.display(), solution.iso().display());
          } else if (wider.compareTo(gear.maximumAperture()) >= 0) {
            settings =
                "%s · %s · %s"
                    .formatted(wider.display(), faster.display(), solution.iso().display());
          } else if (higherIso.compareTo(gear.maximumIso()) <= 0) {
            settings =
                "%s · %s · %s"
                    .formatted(
                        solution.aperture().display(), faster.display(), higherIso.display());
          } else {
            possible = false;
          }
        }
        if (possible) {
          alternatives.add(
              new Alternative(
                  "LESS_BLUR",
                  "Less blur",
                  settings,
                  "Some texture stays in the movement; needs one stop more light.",
                  null));
        }
      }
      return alternatives;
    }

    List<Alternative> stopAlternatives() {
      List<Alternative> alternatives = new ArrayList<>();
      Stop aperture = plan.aperture();
      Stop narrower = aperture.plus(3);
      if (narrower.compareTo(gear.minimumAperture()) <= 0
          && narrower.compareTo(gear.diffractionCap()) <= 0
          && !plan.floorFromMotion()) {
        alternatives.add(
            new Alternative(
                "MORE_DEPTH",
                "More depth of field",
                "%s, one stop narrower".formatted(narrower.display()),
                "Needs a shutter speed one stop slower or ISO one stop higher.",
                null));
      }
      Stop wider = aperture.plus(-3);
      if (wider.compareTo(gear.maximumAperture()) < 0) {
        wider = gear.maximumAperture();
      }
      if (wider.compareTo(aperture) < 0) {
        alternatives.add(
            new Alternative(
                "FASTER_SHUTTER",
                "Faster shutter speed",
                "%s, opening the aperture".formatted(wider.display()),
                "Allows a faster shutter speed or lower ISO, with less depth of field.",
                null));
      }
      if (!plan.floorFromMotion() && !intent.prefersTripod()) {
        alternatives.add(
            new Alternative(
                "TRIPOD_BASE_ISO",
                "Lowest noise",
                "Tripod at %s".formatted(gear.baseIso().display()),
                "The cleanest image, but only for a still subject.",
                null));
      }
      return alternatives.size() > MAX_ALTERNATIVES
          ? alternatives.subList(0, MAX_ALTERNATIVES)
          : alternatives;
    }

    private static SettingRecommendation fixed(
        Setting setting,
        String code,
        String display,
        Set<EvidenceSource> evidence,
        Explanation explanation) {
      return new SettingRecommendation(
          setting, SettingStatus.FIXED, evidence, code, display, null, null, explanation);
    }
  }

  // --- display helpers -------------------------------------------------------------------------

  static <T> T first(List<T> preference, Set<T> supported) {
    return preference.stream()
        .filter(supported::contains)
        .findFirst()
        .orElseGet(() -> supported.iterator().next());
  }

  static String display(Enum<?> value) {
    String words = value.name().replace('_', ' ').toLowerCase();
    return Character.toUpperCase(words.charAt(0)) + words.substring(1);
  }

  static String stops(int thirds) {
    int whole = thirds / 3;
    int rest = thirds % 3;
    String fraction = rest == 0 ? "" : rest == 1 ? "⅓" : "⅔";
    if (whole == 0) {
      return fraction + " stop";
    }
    return whole + fraction + (whole == 1 && rest == 0 ? " stop" : " stops");
  }

  static String mm(double millimetres) {
    return Math.round(millimetres) + " mm";
  }
}
