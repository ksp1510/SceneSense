package com.scenesense.photography.engine;

import com.scenesense.analysis.scene.SceneFacts.Challenge;
import com.scenesense.analysis.scene.SceneFacts.Distance;
import com.scenesense.analysis.scene.SceneFacts.LightSource;
import com.scenesense.analysis.scene.SceneFacts.Motion;
import com.scenesense.analysis.scene.SceneFacts.SceneCategory;
import com.scenesense.analysis.scene.SceneFacts.SubjectKind;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

/**
 * The scene as the engine uses it: content only, never exposure (ADR-0005). Built from scene facts
 * by {@link SceneFactsAdapter}, so a new scene-facts schema changes only the adapter.
 *
 * @param motion the movement the engine plans for, which may be faster than reported
 * @param reportedMotion what the scene analysis reported
 */
public record ShotConditions(
    SceneCategory category,
    SubjectKind subjectKind,
    Distance distance,
    Motion motion,
    Motion reportedMotion,
    LightSource lightSource,
    Set<Challenge> challenges,
    boolean imageUsable) {

  private static final Set<SceneCategory> DEPTH_SCENES =
      EnumSet.of(
          SceneCategory.LANDSCAPE,
          SceneCategory.CITYSCAPE,
          SceneCategory.ARCHITECTURE,
          SceneCategory.GROUP);
  private static final Set<SubjectKind> LIVING_SUBJECTS =
      EnumSet.of(SubjectKind.PERSON, SubjectKind.PEOPLE, SubjectKind.ANIMAL, SubjectKind.BIRD);
  private static final Set<SubjectKind> LIVING_OR_OBJECT_SUBJECTS =
      EnumSet.of(
          SubjectKind.PERSON,
          SubjectKind.PEOPLE,
          SubjectKind.ANIMAL,
          SubjectKind.BIRD,
          SubjectKind.VEHICLE,
          SubjectKind.PLANT,
          SubjectKind.FOOD,
          SubjectKind.OBJECT);

  public ShotConditions {
    // EnumSet: a fixed iteration order keeps recommendations deterministic.
    EnumSet<Challenge> copy = EnumSet.noneOf(Challenge.class);
    copy.addAll(challenges);
    challenges = Collections.unmodifiableSet(copy);
  }

  /** The same scene, planned for different movement (an intent's assumption). */
  public ShotConditions withMotion(Motion planned) {
    return new ShotConditions(
        category,
        subjectKind,
        distance,
        planned,
        reportedMotion,
        lightSource,
        challenges,
        imageUsable);
  }

  /** People and animals: never perfectly still. */
  public boolean livingSubject() {
    return LIVING_SUBJECTS.contains(subjectKind);
  }

  public boolean moving() {
    return motion != Motion.STATIONARY;
  }

  public boolean fastMoving() {
    return motion == Motion.FAST || motion == Motion.UNPREDICTABLE;
  }

  public boolean motionRaised() {
    return motion != reportedMotion;
  }

  public boolean depthScene() {
    return DEPTH_SCENES.contains(category);
  }

  public boolean lowLight() {
    return challenges.contains(Challenge.LOW_LIGHT)
        || lightSource == LightSource.NIGHT_ARTIFICIAL
        || lightSource == LightSource.NIGHT_NATURAL
        || lightSource == LightSource.BLUE_HOUR
        || category == SceneCategory.NIGHT_SKY;
  }

  public boolean highDynamicRange() {
    return challenges.contains(Challenge.HIGH_DYNAMIC_RANGE)
        || challenges.contains(Challenge.BACKLIGHT);
  }

  /** A backlit subject that should be exposed for, rather than a backlit landscape. */
  public boolean backlitSubject() {
    return challenges.contains(Challenge.BACKLIGHT)
        && LIVING_OR_OBJECT_SUBJECTS.contains(subjectKind);
  }
}
