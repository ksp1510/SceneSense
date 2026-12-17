package com.scenesense.photography.engine;

import static com.scenesense.photography.PhotographyFixtures.apsCCamera;
import static com.scenesense.photography.PhotographyFixtures.apsCKit;
import static com.scenesense.photography.PhotographyFixtures.fullFrameCamera;
import static com.scenesense.photography.PhotographyFixtures.portraitPrime;
import static com.scenesense.photography.PhotographyFixtures.scene;
import static com.scenesense.photography.PhotographyFixtures.telephotoZoom;
import static org.assertj.core.api.Assertions.assertThat;

import com.scenesense.analysis.scene.SceneFacts;
import com.scenesense.analysis.scene.SceneFacts.Challenge;
import com.scenesense.analysis.scene.SceneFacts.Confidence;
import com.scenesense.analysis.scene.SceneFacts.LightSource;
import com.scenesense.analysis.scene.SceneFacts.Motion;
import com.scenesense.analysis.scene.SceneFacts.SceneCategory;
import com.scenesense.analysis.scene.SceneFacts.SubjectKind;
import com.scenesense.photography.PhotographyFixtures;
import com.scenesense.photography.equipment.EquipmentProfile;
import com.scenesense.photography.exposure.ExposureMath;
import com.scenesense.photography.exposure.Stop;
import com.scenesense.photography.intent.CreativeIntent;
import com.scenesense.photography.model.EvidenceSource;
import com.scenesense.photography.model.Notice;
import com.scenesense.photography.model.Recommendation;
import com.scenesense.photography.model.Setting;
import com.scenesense.photography.model.SettingStatus;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The camera-meter loop (ADR-0005 §3): exact settings from the user's own meter reading. */
class MeterLoopTest {

  private final PhotographyEngine engine = PhotographyFixtures.engine();

  private static final SceneFacts LANDSCAPE =
      scene(SceneCategory.LANDSCAPE, SubjectKind.LANDSCAPE_FEATURE)
          .challenges(Challenge.HIGH_DYNAMIC_RANGE)
          .build();
  private static final SceneFacts BIRD =
      scene(SceneCategory.WILDLIFE, SubjectKind.BIRD)
          .motion(Motion.FAST, Confidence.HIGH)
          .light(LightSource.OVERCAST)
          .build();

  private Recommendation metered(
      SceneFacts facts, EquipmentProfile gear, CreativeIntent intent, MeterReading reading) {
    return engine.recommend(new RecommendationRequest(facts, gear, intent, null, reading));
  }

  private static String value(Recommendation r, Setting setting) {
    return r.setting(setting).display();
  }

  private static int ev(Recommendation r) {
    return ExposureMath.ev100Thirds(
        Stop.aperture(
            Stop.nearestAperture(Double.parseDouble(r.setting(Setting.APERTURE).code())).index()),
        shutterStop(r.setting(Setting.SHUTTER_SPEED).code()),
        Stop.nearestIso(Double.parseDouble(r.setting(Setting.ISO).code())));
  }

  private static Stop shutterStop(String label) {
    double seconds =
        label.endsWith("\"")
            ? Double.parseDouble(label.replace("\"", ""))
            : 1 / Double.parseDouble(label.substring(2));
    return Stop.nearestShutter(seconds);
  }

  /** "1/60 s" or "20 s". */
  private static Stop shutterFromDisplay(String display) {
    String value = display.replace(" s", "");
    return Stop.nearestShutter(
        value.startsWith("1/")
            ? 1 / Double.parseDouble(value.substring(2))
            : Double.parseDouble(value));
  }

  private static String codes(List<Notice> notices) {
    return String.join(",", notices.stream().map(Notice::code).toList());
  }

  @Test
  void sunnyLandscapeKeepsTheMeteredExposureAtTheIntendedAperture() {
    var reading = MeterReading.of(8, 1 / 250.0, 100);
    var r = metered(LANDSCAPE, apsCKit(), null, reading);

    assertThat(value(r, Setting.APERTURE)).isEqualTo("f/8");
    assertThat(value(r, Setting.SHUTTER_SPEED)).isEqualTo("1/250 s");
    assertThat(value(r, Setting.ISO)).isEqualTo("ISO 100");
    assertThat(r.setting(Setting.SHUTTER_SPEED).status()).isEqualTo(SettingStatus.FIXED);
    assertThat(r.setting(Setting.SHUTTER_SPEED).evidence())
        .contains(EvidenceSource.USER_METER_READING);
    assertThat(r.meteredExposure().ev100()).isEqualTo(14.0);
    assertThat(ev(r)).isEqualTo(reading.ev100Thirds());
  }

  @Test
  void dimLandscapeGoesToATripodAtBaseIsoRatherThanRaisingIso() {
    // EV 9: hand-holding at 1/80 s would need f/5.6 and ISO 400 and still fall short,
    // so a tripod at the intended f/8 and base ISO is the better photograph.
    var reading = MeterReading.of(5.6, 1 / 15.0, 100);
    var r = metered(LANDSCAPE, apsCKit(), null, reading);

    assertThat(value(r, Setting.APERTURE)).isEqualTo("f/8");
    assertThat(value(r, Setting.ISO)).isEqualTo("ISO 100");
    assertThat(value(r, Setting.SHUTTER_SPEED)).isEqualTo("1/8 s");
    assertThat(codes(r.warnings())).contains("TRIPOD_REQUIRED");
    assertThat(codes(r.equipmentAdvice())).contains("TRIPOD");
    assertThat(ev(r)).isEqualTo(reading.ev100Thirds());
  }

  @Test
  void slightlyDimLandscapeRaisesIsoWithinTheBalancedCeiling() {
    // EV 11: f/8 at ISO 100 gives 1/30 s; ISO 250 (+1⅓ stops) is the least that reaches the 1/80 s
    // floor.
    var reading = MeterReading.of(5.6, 1 / 60.0, 100);
    var r = metered(LANDSCAPE, apsCKit(), null, reading);

    assertThat(value(r, Setting.APERTURE)).isEqualTo("f/8");
    assertThat(value(r, Setting.SHUTTER_SPEED)).isEqualTo("1/80 s");
    assertThat(value(r, Setting.ISO)).isEqualTo("ISO 250");
    assertThat(r.warnings()).isEmpty();
    assertThat(ev(r)).isEqualTo(reading.ev100Thirds());
  }

  @Test
  void maximumSharpnessPrefersATripodToRaisingIso() {
    var reading = MeterReading.of(5.6, 1 / 60.0, 100);
    var r = metered(LANDSCAPE, apsCKit(), CreativeIntent.MAXIMUM_SHARPNESS, reading);

    assertThat(value(r, Setting.APERTURE)).isEqualTo("f/10");
    assertThat(value(r, Setting.ISO)).isEqualTo("ISO 100");
    assertThat(codes(r.warnings())).contains("TRIPOD_REQUIRED");
    assertThat(ev(r)).isEqualTo(reading.ev100Thirds());
  }

  @Test
  void birdInFlightRaisesIsoToFreezeTheWings() {
    var reading = MeterReading.of(5.6, 1 / 500.0, 400);
    var r = metered(BIRD, new EquipmentProfile(apsCCamera(), telephotoZoom()), null, reading);

    assertThat(value(r, Setting.APERTURE)).isEqualTo("f/5.6");
    assertThat(value(r, Setting.SHUTTER_SPEED)).isEqualTo("1/2000 s");
    assertThat(value(r, Setting.ISO)).isEqualTo("ISO 1600");
    assertThat(r.warnings()).isEmpty();
    assertThat(ev(r)).isEqualTo(reading.ev100Thirds());
  }

  @Test
  void birdInDullLightGoesPastTheIsoCeilingWithAWarning() {
    var reading = MeterReading.of(5.6, 1 / 60.0, 400);
    var r = metered(BIRD, new EquipmentProfile(apsCCamera(), telephotoZoom()), null, reading);

    assertThat(value(r, Setting.SHUTTER_SPEED)).isEqualTo("1/2000 s");
    assertThat(value(r, Setting.ISO)).isEqualTo("ISO 12800");
    assertThat(codes(r.warnings())).contains("HIGH_ISO_FOR_MOTION");
    assertThat(codes(r.warnings())).doesNotContain("TRIPOD_REQUIRED");
    assertThat(ev(r)).isEqualTo(reading.ev100Thirds());
  }

  @Test
  void birdInVeryDullLightWarnsOfMotionBlur() {
    var reading = MeterReading.of(5.6, 1 / 15.0, 400);
    var r = metered(BIRD, new EquipmentProfile(apsCCamera(), telephotoZoom()), null, reading);

    assertThat(value(r, Setting.ISO)).isEqualTo("ISO 12800");
    assertThat(codes(r.warnings())).contains("MOTION_BLUR_LIKELY");
    assertThat(ev(r)).isEqualTo(reading.ev100Thirds());
  }

  @Test
  void tooBrightForTheCameraIsUnsupportedAndSuggestsAnNdFilter() {
    var reading = MeterReading.of(16, 1 / 4000.0, 100);
    var r = metered(LANDSCAPE, apsCKit(), null, reading);

    assertThat(r.setting(Setting.SHUTTER_SPEED).status())
        .isEqualTo(SettingStatus.UNSUPPORTED_BY_EQUIPMENT);
    assertThat(value(r, Setting.SHUTTER_SPEED)).isEqualTo("1/4000 s");
    assertThat(value(r, Setting.APERTURE)).isEqualTo("f/10");
    assertThat(codes(r.warnings())).contains("TOO_BRIGHT_FOR_EQUIPMENT");
    assertThat(codes(r.equipmentAdvice())).contains("ND_FILTER");
  }

  @Test
  void rankedAlternativesAreEquivalentAndValid() {
    var reading = MeterReading.of(8, 1 / 250.0, 100);
    var r = metered(LANDSCAPE, apsCKit(), null, reading);

    assertThat(r.alternatives()).hasSizeBetween(1, 3);
    assertThat(r.alternatives()).allSatisfy(a -> assertThat(a.score()).isBetween(0.0, 1.0));
    assertThat(r.alternatives().stream().map(a -> a.settings().split(" · ")[0]).distinct())
        .hasSameSizeAs(r.alternatives());
    // At least a stop away from the chosen f/8, so not f/7.1, f/8 or f/9.
    assertThat(r.alternatives())
        .allSatisfy(a ->
            assertThat(a.settings())
                .doesNotStartWith("f/8 ")
                .doesNotStartWith("f/7.1 ")
                .doesNotStartWith("f/9 "));
  }

  @Test
  void stillPersonIndoorsKeepsASpeedThatFreezesSmallMovements() {
    // Hand-holding needs 1/80 s, out of reach; but a tripod at base ISO would give 1/15 s and
    // blur the person. The engine keeps 1/60 s, the slowest a still person allows.
    var person =
        scene(SceneCategory.PORTRAIT, SubjectKind.PERSON)
            .light(LightSource.INDOOR_ARTIFICIAL)
            .build();
    var reading = MeterReading.of(5.6, 1 / 15.0, 100);
    var r = metered(person, apsCKit(), null, reading);

    assertThat(value(r, Setting.APERTURE)).isEqualTo("f/5.6");
    assertThat(value(r, Setting.SHUTTER_SPEED)).isEqualTo("1/60 s");
    assertThat(value(r, Setting.ISO)).isEqualTo("ISO 400");
    assertThat(codes(r.warnings())).contains("TRIPOD_REQUIRED");
    assertThat(r.shutterFloor().tripodLimit()).isEqualTo("1/60 s");
    assertThat(ev(r)).isEqualTo(reading.ev100Thirds());
  }

  @Test
  void nightSkyRaisesIsoRatherThanLettingStarsTrail() {
    // 500 ÷ (16 mm × 1.5) ≈ 20.8 s: the slowest nominal speed within it is 20 s.
    var sky =
        scene(SceneCategory.NIGHT_SKY, SubjectKind.SKY)
            .light(LightSource.NIGHT_NATURAL)
            .challenges(Challenge.LOW_LIGHT)
            .build();
    var reading = MeterReading.of(2.8, 15, 3200);
    var r = engine.recommend(new RecommendationRequest(sky, apsCKit(), null, 16.0, reading));

    assertThat(value(r, Setting.APERTURE)).isEqualTo("f/3.5");
    assertThat(value(r, Setting.SHUTTER_SPEED)).isEqualTo("20 s");
    assertThat(value(r, Setting.ISO)).isEqualTo("ISO 4000");
    assertThat(codes(r.warnings())).contains("HIGH_ISO_FOR_MOTION", "TRIPOD_REQUIRED");
    assertThat(codes(r.warnings())).doesNotContain("TOO_DARK_FOR_EQUIPMENT");
    assertThat(ev(r)).isEqualTo(reading.ev100Thirds());
  }

  @Test
  void maximumSharpnessNeverSuggestsADiffractionSoftenedAlternative() {
    var r =
        metered(
            LANDSCAPE,
            apsCKit(),
            CreativeIntent.MAXIMUM_SHARPNESS,
            MeterReading.of(5.6, 1 / 60.0, 100));

    // On APS-C diffraction softens past about f/10; f/11 and narrower are never offered.
    assertThat(r.alternatives())
        .allSatisfy(a -> {
          double f = Double.parseDouble(a.settings().split(" ")[0].substring(2));
          assertThat(f).isLessThanOrEqualTo(10);
        });
    // On a tripod, the hand-holding limit isn't held against the alternatives.
    assertThat(r.alternatives()).allSatisfy(a -> assertThat(a.tradeOff()).doesNotContain("tripod"));
  }

  @Test
  void compensationIsZeroOnceMetered() {
    var r = metered(LANDSCAPE, apsCKit(), null, MeterReading.of(8, 1 / 250.0, 100));
    assertThat(r.setting(Setting.EXPOSURE_COMPENSATION).status()).isEqualTo(SettingStatus.FIXED);
    assertThat(r.setting(Setting.EXPOSURE_COMPENSATION).code()).isEqualTo("0");
  }

  /** Invariants across scenes, intents, equipment and a sweep of meter readings from EV 2 to 17. */
  @Test
  void invariantsHoldForEveryCombination() {
    List<SceneFacts> scenes =
        List.of(
            LANDSCAPE,
            BIRD,
            scene(SceneCategory.PORTRAIT, SubjectKind.PERSON)
                .motion(Motion.SLOW, Confidence.LOW)
                .build(),
            scene(SceneCategory.SPORTS_ACTION, SubjectKind.PEOPLE)
                .motion(Motion.UNPREDICTABLE, Confidence.MEDIUM)
                .build(),
            scene(SceneCategory.NIGHT_SKY, SubjectKind.SKY)
                .light(LightSource.NIGHT_NATURAL)
                .challenges(Challenge.LOW_LIGHT)
                .build(),
            scene(SceneCategory.MACRO_CLOSE_UP, SubjectKind.PLANT).build());
    List<EquipmentProfile> kits =
        List.of(
            apsCKit(),
            new EquipmentProfile(apsCCamera(), telephotoZoom()),
            new EquipmentProfile(fullFrameCamera(), portraitPrime()));
    int checked = 0;
    for (SceneFacts facts : scenes) {
      for (EquipmentProfile gear : kits) {
        for (CreativeIntent intent :
            List.of(CreativeIntent.BALANCED, CreativeIntent.MAXIMUM_SHARPNESS)) {
          for (int evThirds = 6; evThirds <= 51; evThirds += 1) {
            // Meter at f/5.6, ISO 100, with the shutter speed that gives this EV.
            int shutterIndex = evThirds - 15;
            var reading =
                new MeterReading(
                    Stop.nearestAperture(5.6), Stop.shutter(shutterIndex), Stop.iso(0));
            var r = metered(facts, gear, intent, reading);
            checkInvariants(r, gear, reading);
            checked++;
          }
        }
      }
    }
    assertThat(checked).isGreaterThan(1500);
  }

  private static void checkInvariants(
      Recommendation r, EquipmentProfile gear, MeterReading reading) {
    var camera = gear.camera();
    var lens = gear.lens();
    double aperture = Double.parseDouble(r.setting(Setting.APERTURE).code());
    double iso = Double.parseDouble(r.setting(Setting.ISO).code());
    Stop shutter = shutterStop(r.setting(Setting.SHUTTER_SPEED).code());
    String context = "%s at EV %s".formatted(r.intent(), reading.ev100Thirds() / 3.0);

    // Within the equipment's limits (nominal values may differ from specs by rounding).
    assertThat(aperture)
        .as(context)
        .isBetween(lens.maximumApertureWide() * 0.97, lens.minimumAperture() * 1.03);
    assertThat(iso).as(context).isBetween(camera.isoMinimum() * 0.97, camera.isoMaximum() * 1.03);
    assertThat(shutter.exact())
        .as(context)
        .isBetween(camera.fastestShutterSeconds() * 0.9, camera.slowestShutterSeconds() * 1.1);

    // The metered exposure is kept exactly unless the equipment can't reach it.
    boolean unsupported =
        r.setting(Setting.SHUTTER_SPEED).status() == SettingStatus.UNSUPPORTED_BY_EQUIPMENT;
    if (!unsupported) {
      assertThat(ev(r)).as(context).isEqualTo(reading.ev100Thirds());
    } else {
      assertThat(codes(r.warnings()))
          .as(context)
          .containsAnyOf("TOO_BRIGHT_FOR_EQUIPMENT", "TOO_DARK_FOR_EQUIPMENT");
    }

    // A shutter speed slower than the floor always comes with a warning.
    Stop floor = shutterStop(r.shutterFloor().code());
    if (shutter.compareTo(floor) < 0) {
      assertThat(codes(r.warnings()))
          .as(context)
          .containsAnyOf("TRIPOD_REQUIRED", "MOTION_BLUR_LIKELY", "TOO_DARK_FOR_EQUIPMENT");
    }

    // A shutter speed slower than the subject's own limit (still person, stars) is warned about,
    // even on a tripod.
    if (r.shutterFloor().tripodLimit() != null
        && shutter.compareTo(shutterFromDisplay(r.shutterFloor().tripodLimit())) < 0) {
      assertThat(codes(r.warnings()))
          .as(context)
          .containsAnyOf("MOTION_BLUR_LIKELY", "TOO_DARK_FOR_EQUIPMENT");
    }

    // No metered value is ever REQUIRES_METERING.
    assertThat(r.settings()).noneMatch(s -> s.status() == SettingStatus.REQUIRES_METERING);
  }
}
