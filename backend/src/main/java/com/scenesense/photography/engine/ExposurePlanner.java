package com.scenesense.photography.engine;

import com.scenesense.analysis.scene.SceneFacts.Motion;
import com.scenesense.analysis.scene.SceneFacts.SceneCategory;
import com.scenesense.analysis.scene.SceneFacts.SubjectKind;
import com.scenesense.photography.engine.ExposurePlan.SubjectLimit;
import com.scenesense.photography.exposure.Stop;
import com.scenesense.photography.intent.IntentProfile;
import com.scenesense.photography.intent.IntentProfile.ApertureStrategy;
import com.scenesense.photography.model.ShutterFloor.Cause;

/** Turns an intent, a scene and equipment limits into an {@link ExposurePlan}. */
final class ExposurePlanner {

  private static final int THIRDS_PER_STOP = 3;

  private final PhotographyHeuristics heuristics;

  ExposurePlanner(PhotographyHeuristics heuristics) {
    this.heuristics = heuristics;
  }

  ExposurePlan plan(IntentProfile intent, ShotConditions scene, ResolvedEquipment gear) {
    Stop depthTarget = sceneTarget(scene, gear);
    Stop wanted =
        intent.apertureStrategy() == ApertureStrategy.LENS_SWEET_SPOT
            ? max(depthTarget, sweetSpot(gear, scene))
            : depthTarget;
    Stop aperture = clamp(wanted, gear.maximumAperture(), gear.minimumAperture());
    boolean limitedByDiffraction = false;
    if (aperture.compareTo(gear.diffractionCap()) > 0) {
      // Wider than the cap only if the lens can't open that far.
      aperture = max(gear.diffractionCap(), gear.maximumAperture());
      limitedByDiffraction = true;
    }

    SubjectLimit subjectLimit = subjectLimit(scene);
    Stop motionFloor = motionFloor(subjectLimit, scene, gear);
    Stop shakeFloor = shakeFloor(intent, gear);
    Stop floor =
        motionFloor != null && motionFloor.compareTo(shakeFloor) >= 0 ? motionFloor : shakeFloor;
    Cause cause = floor == motionFloor ? Cause.SUBJECT_MOTION : Cause.CAMERA_SHAKE;
    boolean beyondCamera = floor.compareTo(gear.fastestShutter()) > 0;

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
        isoCeiling(intent, scene, gear));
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

  private Stop motionFloor(SubjectLimit limit, ShotConditions scene, ResolvedEquipment gear) {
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
