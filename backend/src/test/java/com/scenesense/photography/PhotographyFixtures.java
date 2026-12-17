package com.scenesense.photography;

import com.scenesense.analysis.scene.SceneFacts;
import com.scenesense.analysis.scene.SceneFacts.ApparentBrightness;
import com.scenesense.analysis.scene.SceneFacts.Challenge;
import com.scenesense.analysis.scene.SceneFacts.Confidence;
import com.scenesense.analysis.scene.SceneFacts.Contrast;
import com.scenesense.analysis.scene.SceneFacts.Distance;
import com.scenesense.analysis.scene.SceneFacts.Environment;
import com.scenesense.analysis.scene.SceneFacts.LightDirection;
import com.scenesense.analysis.scene.SceneFacts.LightQuality;
import com.scenesense.analysis.scene.SceneFacts.LightSource;
import com.scenesense.analysis.scene.SceneFacts.Motion;
import com.scenesense.analysis.scene.SceneFacts.SceneCategory;
import com.scenesense.analysis.scene.SceneFacts.SubjectKind;
import com.scenesense.photography.engine.PhotographyDataLoader;
import com.scenesense.photography.engine.PhotographyEngine;
import com.scenesense.photography.equipment.CameraSpec;
import com.scenesense.photography.equipment.EquipmentProfile;
import com.scenesense.photography.equipment.ExposureMode;
import com.scenesense.photography.equipment.FocusArea;
import com.scenesense.photography.equipment.FocusMode;
import com.scenesense.photography.equipment.LensSpec;
import com.scenesense.photography.equipment.MeteringMode;
import com.scenesense.photography.equipment.SensorFormat;
import com.scenesense.photography.equipment.SpecSource;
import com.scenesense.photography.equipment.Stabilisation;
import java.util.EnumSet;
import java.util.List;
import tools.jackson.databind.json.JsonMapper;

/**
 * MOCK equipment and scenes for tests. The equipment is invented to exercise the engine; it is not
 * the specification of any real camera or lens.
 */
public final class PhotographyFixtures {

  private PhotographyFixtures() {}

  public static PhotographyDataLoader loader() {
    return new PhotographyDataLoader(JsonMapper.builder().build());
  }

  public static PhotographyEngine engine() {
    PhotographyDataLoader loader = loader();
    return new PhotographyEngine(loader.intents(), loader.heuristics());
  }

  /** MOCK APS-C body, ISO 100–12800, 30 s–1/4000 s (TDD §6.3), no body stabilisation. */
  public static CameraSpec apsCCamera() {
    return camera(
        "MOCK APS-C body", SensorFormat.APS_C, 100, 12800, 1 / 4000.0, Stabilisation.NONE);
  }

  /** MOCK full-frame body, ISO 100–51200, 30 s–1/8000 s, stabilised body rated 5 stops. */
  public static CameraSpec fullFrameCamera() {
    return camera(
        "MOCK full-frame body",
        SensorFormat.FULL_FRAME,
        100,
        51200,
        1 / 8000.0,
        Stabilisation.rated(5));
  }

  public static CameraSpec camera(
      String name,
      SensorFormat format,
      double isoMin,
      double isoMax,
      double fastest,
      Stabilisation body) {
    return new CameraSpec(
        name,
        SpecSource.MOCK,
        format,
        null,
        "MOCK",
        isoMin,
        isoMax,
        30,
        fastest,
        EnumSet.allOf(ExposureMode.class),
        EnumSet.allOf(FocusMode.class),
        EnumSet.of(
            FocusArea.SINGLE_POINT,
            FocusArea.ZONE,
            FocusArea.WIDE,
            FocusArea.TRACKING,
            FocusArea.FACE_EYE_DETECTION,
            FocusArea.ANIMAL_DETECTION),
        EnumSet.of(MeteringMode.EVALUATIVE, MeteringMode.CENTRE_WEIGHTED, MeteringMode.SPOT),
        body,
        true,
        true);
  }

  /** MOCK 16–50 mm f/3.5–5.6 zoom, f/22 minimum, unstabilised (TDD §6.3). */
  public static LensSpec kitZoom() {
    return new LensSpec(
        "MOCK 16-50mm F3.5-5.6", SpecSource.MOCK, "MOCK", 16, 50, 3.5, 5.6, 22, Stabilisation.NONE);
  }

  /** MOCK 85 mm f/1.8 prime, f/16 minimum, unstabilised. */
  public static LensSpec portraitPrime() {
    return new LensSpec(
        "MOCK 85mm F1.8", SpecSource.MOCK, "MOCK", 85, 85, 1.8, 1.8, 16, Stabilisation.NONE);
  }

  /** MOCK 100–400 mm f/4.5–5.6 zoom, f/32 minimum, stabilised with no rating. */
  public static LensSpec telephotoZoom() {
    return new LensSpec(
        "MOCK 100-400mm F4.5-5.6",
        SpecSource.MOCK,
        "MOCK",
        100,
        400,
        4.5,
        5.6,
        32,
        Stabilisation.unrated());
  }

  public static EquipmentProfile apsCKit() {
    return new EquipmentProfile(apsCCamera(), kitZoom());
  }

  /** A scene with sensible defaults; change what the test is about. */
  public static Scene scene(SceneCategory category, SubjectKind subject) {
    return new Scene(category, subject);
  }

  public static final class Scene {
    private final SceneCategory category;
    private final SubjectKind subject;
    private Motion motion = Motion.STATIONARY;
    private Confidence motionConfidence = Confidence.HIGH;
    private LightSource light = LightSource.DIRECT_SUN;
    private List<Challenge> challenges = List.of();
    private boolean usable = true;
    private Distance distance = Distance.MEDIUM;

    Scene(SceneCategory category, SubjectKind subject) {
      this.category = category;
      this.subject = subject;
    }

    public Scene motion(Motion value, Confidence confidence) {
      motion = value;
      motionConfidence = confidence;
      return this;
    }

    public Scene light(LightSource value) {
      light = value;
      return this;
    }

    public Scene challenges(Challenge... values) {
      challenges = List.of(values);
      return this;
    }

    public Scene unusable() {
      usable = false;
      return this;
    }

    public Scene distance(Distance value) {
      distance = value;
      return this;
    }

    public SceneFacts build() {
      return new SceneFacts(
          new SceneFacts.ImageQuality(usable, List.of()),
          category,
          Confidence.HIGH,
          Environment.OUTDOOR,
          new SceneFacts.PrimarySubject("test subject", subject, distance, Confidence.HIGH),
          List.of(),
          new SceneFacts.Lighting(
              light,
              LightQuality.HARD,
              LightDirection.FRONT,
              ApparentBrightness.BRIGHT,
              Contrast.MEDIUM,
              Confidence.HIGH),
          new SceneFacts.Movement(motion, null, motionConfidence),
          challenges,
          List.of(),
          List.of(),
          List.of(),
          List.of());
    }
  }
}
