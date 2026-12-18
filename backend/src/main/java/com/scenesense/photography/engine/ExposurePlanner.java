package com.scenesense.photography.engine;

import com.scenesense.analysis.scene.SceneFacts.LightSource;
import com.scenesense.analysis.scene.SceneFacts.Motion;
import com.scenesense.analysis.scene.SceneFacts.SceneCategory;
import com.scenesense.analysis.scene.SceneFacts.SubjectKind;
import com.scenesense.photography.engine.ExposurePlan.BlurKind;
import com.scenesense.photography.engine.ExposurePlan.SubjectLimit;
import com.scenesense.photography.exposure.Stop;
import com.scenesense.photography.intent.IntentProfile;
import com.scenesense.photography.intent.IntentProfile.ApertureStrategy;
import com.scenesense.photography.intent.IntentProfile.BlurTarget;
import com.scenesense.photography.model.ShutterFloor.Cause;
import java.util.EnumSet;
import java.util.Set;

/** Turns an intent, a scene and equipment limits into an {@link ExposurePlan}. */
final class ExposurePlanner {

  private static final int THIRDS_PER_STOP = 3;

  private static final Set<LightSource> NIGHT_LIGHT =
      EnumSet.of(LightSource.NIGHT_ARTIFICIAL, LightSource.NIGHT_NATURAL, LightSource.BLUE_HOUR);
  private static final Set<SceneCategory> NIGHT_LIGHT_SCENES =
      EnumSet.of(SceneCategory.CITYSCAPE, SceneCategory.STREET, SceneCategory.NIGHT_SKY);
  private static final Set<SubjectKind> PANNING_SUBJECTS =
      EnumSet.of(
          SubjectKind.PERSON,
          SubjectKind.PEOPLE,
          SubjectKind.ANIMAL,
          SubjectKind.BIRD,
          SubjectKind.VEHICLE);

  private final PhotographyHeuristics heuristics;

  ExposurePlanner(PhotographyHeuristics heuristics) {
    this.heuristics = heuristics;
  }

  ExposurePlan plan(IntentProfile intent, ShotConditions scene, ResolvedEquipment gear) {
    Stop sceneTarget = sceneTarget(scene, gear);
    Stop wanted =
        switch (intent.apertureStrategy()) {
          case SCENE_TARGET -> sceneTarget;
          case LENS_SWEET_SPOT -> max(sceneTarget, sweetSpot(gear, scene));
          case WIDE_OPEN -> gear.maximumAperture();
          case INTENT_TARGET -> intentTarget(intent, scene, gear);
        };
    Stop aperture = clamp(wanted, gear.maximumAperture(), gear.minimumAperture());
    boolean limitedByDiffraction = false;
    if (aperture.compareTo(gear.diffractionCap()) > 0
        && intent.apertureStrategy() != ApertureStrategy.WIDE_OPEN) {
      // Wider than the cap only if the lens can't open that far.
      aperture = max(gear.diffractionCap(), gear.maximumAperture());
      limitedByDiffraction = true;
    }
    // The aperture alternatives are ranked against: the scene's depth, unless the intent chooses.
    boolean intentChooses =
        intent.apertureStrategy() == ApertureStrategy.WIDE_OPEN
            || intent.apertureStrategy() == ApertureStrategy.INTENT_TARGET;
    Stop depthTarget = intentChooses ? wanted : sceneTarget;

    // A blur intent wants the subject's movement to show, so the subject sets no floor.
    SubjectLimit subjectLimit = intent.blurIntent() ? null : subjectLimit(scene);
    Stop motionFloor = motionFloor(subjectLimit, scene, gear, intent.motionFloorMultiplier());
    Stop shakeFloor = shakeFloor(intent, gear);
    Stop floor =
        motionFloor != null && motionFloor.compareTo(shakeFloor) >= 0 ? motionFloor : shakeFloor;
    Cause cause = floor == motionFloor ? Cause.SUBJECT_MOTION : Cause.CAMERA_SHAKE;
    boolean beyondCamera = floor.compareTo(gear.fastestShutter()) > 0;

    BlurKind blurKind = intent.blurIntent() ? blurKind(scene) : null;
    Stop shutterTarget = null;
    if (blurKind != null) {
      BlurTarget target =
          switch (blurKind) {
            case PANNING -> intent.blurTargets().panning();
            case FLOWING -> intent.blurTargets().flowing();
            case NIGHT_LIGHTS -> intent.blurTargets().nightLights();
          };
      shutterTarget =
          clamp(
              Stop.nearestShutter(target.seconds()), gear.slowestShutter(), gear.fastestShutter());
    }

    return new ExposurePlan(
        aperture,
        clamp(
            depthTarget,
            gear.maximumAperture(),
            min(gear.minimumAperture(), gear.diffractionCap())),
        limitedByDiffraction,
        motionFloor,
        subjectLimit,
        shakeFloor,
        floor,
        cause,
        beyondCamera,
        isoCeiling(intent, scene, gear),
        wanted,
        shutterTarget,
        blurKind);
  }

  /** The intent's own f-number: a group's, a large sensor's, or the default. */
  private static Stop intentTarget(
      IntentProfile intent, ShotConditions scene, ResolvedEquipment gear) {
    var target = intent.apertureTarget();
    double f = target.fNumber();
    boolean group =
        scene.category() == SceneCategory.GROUP || scene.subjectKind() == SubjectKind.PEOPLE;
    if (group && target.groupFNumber() != null) {
      f = target.groupFNumber();
    } else if (gear.cropFactor() <= 1.0 && target.largeSensorFNumber() != null) {
      f = target.largeSensorFNumber();
    }
    return Stop.nearestAperture(f);
  }

  /** What the blur shows: lights at night, a moving subject followed with the camera, or flow. */
  static BlurKind blurKind(ShotConditions scene) {
    boolean night =
        NIGHT_LIGHT.contains(scene.lightSource()) || scene.category() == SceneCategory.NIGHT_SKY;
    if (night
        && (scene.subjectKind() == SubjectKind.VEHICLE
            || scene.subjectKind() == SubjectKind.SKY
            || NIGHT_LIGHT_SCENES.contains(scene.category()))) {
      return BlurKind.NIGHT_LIGHTS;
    }
    if (PANNING_SUBJECTS.contains(scene.subjectKind())
        && scene.reportedMotion() != Motion.STATIONARY) {
      return BlurKind.PANNING;
    }
    return BlurKind.FLOWING;
  }

  private Stop sceneTarget(ShotConditions scene, ResolvedEquipment gear) {
    var target = heuristics.sceneApertureTargets().get(scene.category());
    return target.wideOpen() ? gear.maximumAperture() : Stop.nearestAperture(target.fNumber());
  }

  private Stop sweetSpot(ResolvedEquipment gear, ShotConditions scene) {
    var rule = heuristics.sweetSpot();
    double stops =
        scene.fastMoving() ? rule.movingSubjectStopsBelowMaximum() : rule.stopsBelowMaximum();
    int offset = (int) Math.round(stops * THIRDS_PER_STOP);
    return gear.maximumAperture().plus(offset);
  }

  /**
   * Stars move across the sky and a "still" person or animal still moves a little, so both limit
   * the shutter speed even on a tripod.
   */
  private static SubjectLimit subjectLimit(ShotConditions scene) {
    if (scene.category() == SceneCategory.NIGHT_SKY) {
      return SubjectLimit.STAR_TRAILS;
    }
    if (scene.motion() != Motion.STATIONARY) {
      return SubjectLimit.MOVEMENT;
    }
    return scene.livingSubject() ? SubjectLimit.STILL_LIVING_SUBJECT : null;
  }

  private Stop motionFloor(
      SubjectLimit limit, ShotConditions scene, ResolvedEquipment gear, double multiplier) {
    if (limit == null) {
      return null;
    }
    double seconds =
        switch (limit) {
          case STAR_TRAILS ->
              heuristics.starTrails().maximumSeconds(gear.focalLengthMm(), gear.cropFactor());
          case STILL_LIVING_SUBJECT -> heuristics.stationaryLivingSubjectShutter().seconds();
          case MOVEMENT ->
              scene.subjectKind() == SubjectKind.BIRD && scene.fastMoving()
                  ? heuristics.fastBirdShutter().seconds()
                  : heuristics.motionShutter().get(scene.motion()).seconds();
        };
    // An intent that freezes movement asks for more than the usual margin; stars aren't affected.
    if (limit != SubjectLimit.STAR_TRAILS) {
      seconds /= multiplier;
    }
    return Stop.shutterAtLeastAsFastAs(seconds);
  }

  /** Reciprocal rule: 1 / (focal × crop × multiplier), relaxed by stabilisation. */
  private static Stop shakeFloor(IntentProfile intent, ResolvedEquipment gear) {
    double seconds =
        Math.pow(2, gear.stabilisationCreditStops())
            / (gear.focalLengthMm() * gear.cropFactor() * intent.shakeMultiplier());
    return Stop.shutterAtLeastAsFastAs(seconds);
  }

  private static Stop isoCeiling(
      IntentProfile intent, ShotConditions scene, ResolvedEquipment gear) {
    var policy = intent.iso();
    int stops = policy.ceilingStops();
    if (scene.moving()) {
      stops = Math.max(stops, policy.movingSubjectCeilingStops());
    }
    if (scene.lowLight()) {
      stops = Math.max(stops, policy.lowLightCeilingStops());
    }
    return min(gear.baseIso().plus(stops * THIRDS_PER_STOP), gear.maximumIso());
  }

  static Stop clamp(Stop value, Stop low, Stop high) {
    return max(low, min(value, high));
  }

  static Stop max(Stop a, Stop b) {
    return a.compareTo(b) >= 0 ? a : b;
  }

  static Stop min(Stop a, Stop b) {
    return a.compareTo(b) <= 0 ? a : b;
  }
}
