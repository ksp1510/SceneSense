package com.scenesense.analysis.scene;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * What the vision model reports about a captured frame: scene content only, never exposure values
 * or camera settings (ADR-0005). Settings are calculated later by the deterministic engine (Phase
 * 5).
 *
 * <p>This record mirrors {@code ai/scene-facts.v1.schema.json}, the strict JSON Schema sent to the
 * model; {@code SceneFactsSchemaTest} keeps the two in step. A change to either is a new schema
 * version ({@link SceneFactsVersions#SCHEMA}).
 *
 * <p>Confidence is categorical on purpose. A model's self-reported confidence is not calibrated,
 * and a number such as 0.82 would suggest a precision it does not have.
 */
public record SceneFacts(
    @Valid @NotNull ImageQuality imageQuality,
    @NotNull SceneCategory sceneCategory,
    @NotNull Confidence sceneCategoryConfidence,
    @NotNull Environment environment,
    @Valid @NotNull PrimarySubject primarySubject,
    @NotNull @Size(max = 5) List<@NotBlank @Size(max = MAX_TEXT) String> secondarySubjects,
    @Valid @NotNull Lighting lighting,
    @Valid @NotNull Movement movement,
    @NotNull @Size(max = 6) List<@NotNull Challenge> challenges,
    @NotNull @Size(max = 4) List<@NotBlank @Size(max = MAX_TEXT) String> compositionSuggestions,
    @NotNull @Size(max = 6) List<@NotBlank @Size(max = MAX_TEXT) String> observations,
    @NotNull @Size(max = 4) List<@NotBlank @Size(max = MAX_TEXT) String> assumptions,
    @NotNull @Size(max = 4) List<@NotBlank @Size(max = MAX_TEXT) String> uncertainties) {

  /**
   * A generous bound on free-text items. Structured Outputs can't limit string length, so the
   * prompt asks for short items and this rejects runaway output.
   */
  public static final int MAX_TEXT = 400;

  public record ImageQuality(
      boolean usable, @NotNull @Size(max = 6) List<@NotNull ImageIssue> issues) {}

  public record PrimarySubject(
      @NotBlank @Size(max = MAX_TEXT) String description,
      @NotNull SubjectKind kind,
      @NotNull Distance approximateDistance,
      @NotNull Confidence confidence) {}

  public record Lighting(
      @NotNull LightSource source,
      @NotNull LightQuality quality,
      @NotNull LightDirection direction,
      @NotNull ApparentBrightness apparentBrightness,
      @NotNull Contrast contrast,
      @NotNull Confidence confidence) {}

  public record Movement(
      @NotNull Motion primarySubject,
      @Size(max = MAX_TEXT) String description,
      @NotNull Confidence confidence) {}

  public enum Confidence {
    LOW,
    MEDIUM,
    HIGH
  }

  public enum ImageIssue {
    TOO_DARK,
    TOO_BRIGHT,
    MOTION_BLUR,
    OUT_OF_FOCUS,
    OBSTRUCTED,
    NO_CLEAR_SCENE
  }

  public enum SceneCategory {
    LANDSCAPE,
    CITYSCAPE,
    ARCHITECTURE,
    INTERIOR,
    PORTRAIT,
    GROUP,
    STREET,
    WILDLIFE,
    PET,
    SPORTS_ACTION,
    EVENT_PERFORMANCE,
    MACRO_CLOSE_UP,
    FOOD,
    STILL_LIFE,
    NIGHT_SKY,
    OTHER
  }

  public enum Environment {
    INDOOR,
    OUTDOOR,
    UNCERTAIN
  }

  public enum SubjectKind {
    PERSON,
    PEOPLE,
    ANIMAL,
    BIRD,
    VEHICLE,
    BUILDING,
    LANDSCAPE_FEATURE,
    PLANT,
    FOOD,
    OBJECT,
    SKY,
    NONE_CLEAR
  }

  /** Rough distance from the camera, as it appears in the frame. */
  public enum Distance {
    VERY_CLOSE,
    CLOSE,
    MEDIUM,
    FAR,
    VERY_FAR,
    UNKNOWN
  }

  public enum LightSource {
    DIRECT_SUN,
    OVERCAST,
    OPEN_SHADE,
    GOLDEN_HOUR,
    BLUE_HOUR,
    NIGHT_ARTIFICIAL,
    NIGHT_NATURAL,
    INDOOR_ARTIFICIAL,
    INDOOR_WINDOW,
    MIXED,
    UNKNOWN
  }

  public enum LightQuality {
    HARD,
    SOFT,
    MIXED,
    UNKNOWN
  }

  public enum LightDirection {
    FRONT,
    SIDE,
    BACK,
    TOP,
    DIFFUSE,
    MIXED,
    UNKNOWN
  }

  /**
   * How bright the scene looks in the phone's frame. Relative and approximate: the phone has
   * already auto-exposed the frame, so this is not a luminance measurement (ADR-0005).
   */
  public enum ApparentBrightness {
    VERY_DARK,
    DARK,
    MEDIUM,
    BRIGHT,
    VERY_BRIGHT
  }

  public enum Contrast {
    LOW,
    MEDIUM,
    HIGH
  }

  public enum Motion {
    STATIONARY,
    SLOW,
    MODERATE,
    FAST,
    UNPREDICTABLE,
    UNKNOWN
  }

  public enum Challenge {
    HIGH_DYNAMIC_RANGE,
    BACKLIGHT,
    LOW_LIGHT,
    MIXED_COLOUR_TEMPERATURE,
    FAST_MOTION,
    DISTANT_SUBJECT,
    BUSY_BACKGROUND,
    REFLECTIONS,
    HAZE_OR_FOG,
    WIND_MOVEMENT,
    LOW_CONTRAST,
    CAMERA_SHAKE_RISK
  }
}
