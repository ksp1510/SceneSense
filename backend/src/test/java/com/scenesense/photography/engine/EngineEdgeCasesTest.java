package com.scenesense.photography.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;

import com.scenesense.analysis.scene.SceneFacts;
import com.scenesense.analysis.scene.SceneFacts.Confidence;
import com.scenesense.analysis.scene.SceneFacts.LightSource;
import com.scenesense.analysis.scene.SceneFacts.Motion;
import com.scenesense.analysis.scene.SceneFacts.SceneCategory;
import com.scenesense.analysis.scene.SceneFacts.SubjectKind;
import com.scenesense.photography.PhotographyFixtures;
import com.scenesense.photography.equipment.CameraSpec;
import com.scenesense.photography.equipment.EquipmentProfile;
import com.scenesense.photography.equipment.GenericEquipment;
import com.scenesense.photography.equipment.GenericProfile;
import com.scenesense.photography.equipment.LensSpec;
import com.scenesense.photography.equipment.SensorFormat;
import com.scenesense.photography.equipment.SpecSource;
import com.scenesense.photography.equipment.Stabilisation;
import com.scenesense.photography.intent.CreativeIntent;
import com.scenesense.photography.model.Recommendation;
import com.scenesense.photography.model.Setting;
import com.scenesense.photography.model.SettingRecommendation;
import com.scenesense.photography.model.SettingStatus;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * The engine at the edges of what the API accepts (PHASE-5-PLAN §6.2): every scene category and
 * subject, every intent, with and without meter readings, on generic profiles and on unusual
 * user-entered equipment. Nothing may throw, and every fixed exposure value must be within the
 * equipment's limits (or be marked unsupported).
 */
class EngineEdgeCasesTest {

  private static final double LABEL_TOLERANCE = 1.06; // nominal labels vs exact third stops

  private final PhotographyEngine engine = PhotographyFixtures.engine();
  private final GenericEquipment generic = PhotographyFixtures.loader().genericEquipment();

  private static final List<MeterReading> METER_READINGS =
      Arrays.asList(
          null,
          MeterReading.of(8, 1 / 250.0, 100),
          MeterReading.of(0.8, 30, 409600), // very dark
          MeterReading.of(45, 1 / 16000.0, 25)); // very bright

  @Test
  void neverThrowsAndStaysWithinTheEquipment() {
    List<EquipmentProfile> equipment = new ArrayList<>();
    generic.profiles().stream().map(GenericProfile::equipment).forEach(equipment::add);
    equipment.addAll(unusualEquipment());

    Motion[] motions = Motion.values();
    LightSource[] lights = LightSource.values();
    int runs = 0;
    int index = 0;
    for (SceneCategory category : SceneCategory.values()) {
      for (SubjectKind subject : SubjectKind.values()) {
        index++;
        SceneFacts facts =
            PhotographyFixtures.scene(category, subject)
                .motion(motions[index % motions.length], Confidence.values()[index % 3])
                .light(lights[index % lights.length])
                .build();
        for (EquipmentProfile gear : equipment) {
          for (CreativeIntent intent : CreativeIntent.values()) {
            for (MeterReading meter : METER_READINGS) {
              String context =
                  "%s/%s on %s + %s, %s, meter %s"
                      .formatted(
                          category,
                          subject,
                          gear.camera().name(),
                          gear.lens().name(),
                          intent,
                          meter);
              Recommendation r;
              try {
                r = engine.recommend(new RecommendationRequest(facts, gear, intent, null, meter));
              } catch (RuntimeException e) {
                throw new AssertionError("Threw for " + context, e);
              }
              checkWithinLimits(r, gear, context);
              runs++;
            }
          }
        }
      }
    }
    assertThat(runs).isGreaterThan(50_000);
  }

  private static void checkWithinLimits(Recommendation r, EquipmentProfile gear, String context) {
    CameraSpec camera = gear.camera();
    LensSpec lens = gear.lens();
    double widest = lens.maximumApertureWide(); // any focal length: the widest the lens opens
    for (SettingRecommendation s : r.settings()) {
      if (s.status() == SettingStatus.UNSUPPORTED_BY_EQUIPMENT) {
        continue;
      }
      switch (s.setting()) {
        case APERTURE -> {
          if (s.status() == SettingStatus.FIXED) {
            double f = Double.parseDouble(s.code());
            within(
                f,
                Math.max(widest, 0.8),
                Math.min(lens.minimumAperture(), 45),
                context + " aperture");
          }
        }
        case SHUTTER_SPEED -> {
          if (s.status() == SettingStatus.FIXED) {
            within(
                seconds(s.code()),
                Math.max(camera.fastestShutterSeconds(), 1 / 16000.0),
                Math.min(camera.slowestShutterSeconds(), 32),
                context + " shutter");
          }
        }
        case ISO -> {
          if (s.status() == SettingStatus.FIXED) {
            iso(Double.parseDouble(s.code()), camera, context);
          } else if (s.status() == SettingStatus.RANGE) {
            iso(Double.parseDouble(s.minimum()), camera, context);
            iso(Double.parseDouble(s.maximum()), camera, context);
          }
        }
        default -> {}
      }
    }
    assertThat(r.setting(Setting.SHUTTER_SPEED)).as(context).isNotNull();
    // ADR-0005: no meter reading, no shutter speed, whatever the intent.
    if (r.meteredExposure() == null) {
      assertThat(r.setting(Setting.SHUTTER_SPEED).code()).as(context).isNull();
    }
  }

  private static void iso(double value, CameraSpec camera, String context) {
    within(
        value,
        Math.max(camera.isoMinimum(), 25),
        Math.min(camera.isoMaximum(), 409600),
        context + " ISO");
  }

  private static void within(double value, double min, double max, String context) {
    if (value < min / LABEL_TOLERANCE || value > max * LABEL_TOLERANCE) {
      fail("%s: %s is outside %s–%s".formatted(context, value, min, max));
    }
  }

  /** "1/250" or "30\"" as seconds. */
  private static double seconds(String label) {
    if (label.startsWith("1/")) {
      return 1 / Double.parseDouble(label.substring(2));
    }
    return Double.parseDouble(label.replace("\"", ""));
  }

  /** User-entered equipment the API accepts, at its edges. */
  static List<EquipmentProfile> unusualEquipment() {
    return List.of(
        // 1-inch body: the diffraction cap (about f/5.9) is wider than the lens's long end.
        gear(
            camera("1-inch body", SensorFormat.ONE_INCH, null, 125, 12800, 30, 1 / 32000.0),
            lens("8.8–36.8 mm f/1.8–6.3", 8.8, 36.8, 1.8, 6.3, 11)),
        // The largest crop factor the API accepts.
        gear(
            camera("crop 6 body", SensorFormat.ONE_INCH, 6.0, 100, 3200, 30, 1 / 2000.0),
            lens("50 mm f/2.8", 50, 50, 2.8, 2.8, 22)),
        // Scale extremes: ISO 25–819200, 3600 s–1/64000 s, f/0.7–f/64.
        gear(
            camera("extreme body", SensorFormat.FULL_FRAME, null, 25, 819200, 3600, 1 / 64000.0),
            lens("extreme lens", 10, 2000, 0.7, 8, 64)),
        // A prime that barely stops down, on a slow-shutter body.
        gear(
            camera("slow body", SensorFormat.APS_C, null, 200, 3200, 1, 1 / 30.0),
            lens("50 mm f/1.8 to f/2", 50, 50, 1.8, 1.8, 2)),
        // A long lens on a medium-format body.
        gear(
            camera("medium format", SensorFormat.MEDIUM_FORMAT, null, 100, 12800, 60, 1 / 4000.0),
            lens("2000 mm f/8", 2000, 2000, 8, 8, 32)));
  }

  private static EquipmentProfile gear(CameraSpec camera, LensSpec lens) {
    return new EquipmentProfile(camera, lens);
  }

  private static CameraSpec camera(
      String name,
      SensorFormat format,
      Double crop,
      double isoMin,
      double isoMax,
      double slowest,
      double fastest) {
    GenericEquipment.Capabilities base =
        PhotographyFixtures.loader().genericEquipment().baseCapabilities();
    return new CameraSpec(
        name,
        SpecSource.USER_INPUT,
        format,
        crop,
        "Not specified",
        isoMin,
        isoMax,
        slowest,
        fastest,
        base.exposureModes(),
        base.focusModes(),
        base.focusAreas(),
        base.meteringModes(),
        Stabilisation.UNKNOWN,
        true,
        false);
  }

  private static LensSpec lens(
      String name, double min, double max, double wide, double tele, double narrowest) {
    return new LensSpec(
        name,
        SpecSource.USER_INPUT,
        "Not specified",
        min,
        max,
        wide,
        tele,
        narrowest,
        Stabilisation.UNKNOWN);
  }
}
