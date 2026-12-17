package com.scenesense.photography.engine;

import com.scenesense.analysis.scene.SceneFacts;
import com.scenesense.analysis.scene.SceneFacts.Confidence;
import com.scenesense.analysis.scene.SceneFacts.Motion;
import java.util.HashSet;

/**
 * Maps scene facts v1 to {@link ShotConditions}. Uncertain movement is planned for as one level
 * faster, because a shutter speed that is too slow ruins a photograph and one that is a little too
 * fast only costs some ISO.
 */
public final class SceneFactsAdapter {

  private SceneFactsAdapter() {}

  public static ShotConditions adapt(SceneFacts facts) {
    Motion reported = facts.movement().primarySubject();
    return new ShotConditions(
        facts.sceneCategory(),
        facts.primarySubject().kind(),
        facts.primarySubject().approximateDistance(),
        plannedMotion(reported, facts.movement().confidence()),
        reported,
        facts.lighting().source(),
        // Tolerates a repeated challenge, which Set.copyOf would refuse.
        new HashSet<>(facts.challenges()),
        facts.imageQuality().usable());
  }

  static Motion plannedMotion(Motion reported, Confidence confidence) {
    if (reported == Motion.UNKNOWN) {
      return Motion.SLOW;
    }
    if (confidence != Confidence.LOW) {
      return reported;
    }
    return switch (reported) {
      case STATIONARY -> Motion.SLOW;
      case SLOW -> Motion.MODERATE;
      case MODERATE -> Motion.FAST;
      case FAST, UNPREDICTABLE, UNKNOWN -> reported;
    };
  }
}
