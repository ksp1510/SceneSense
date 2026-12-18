package com.scenesense.photography.engine;

import static com.scenesense.photography.PhotographyFixtures.apsCCamera;
import static com.scenesense.photography.PhotographyFixtures.apsCKit;
import static com.scenesense.photography.PhotographyFixtures.fullFrameCamera;
import static com.scenesense.photography.PhotographyFixtures.kitZoom;
import static com.scenesense.photography.PhotographyFixtures.portraitPrime;
import static com.scenesense.photography.PhotographyFixtures.scene;
import static com.scenesense.photography.PhotographyFixtures.telephotoZoom;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.scenesense.analysis.scene.SceneFacts;
import com.scenesense.analysis.scene.SceneFacts.Confidence;
import com.scenesense.analysis.scene.SceneFacts.Distance;
import com.scenesense.analysis.scene.SceneFacts.LightSource;
import com.scenesense.analysis.scene.SceneFacts.Motion;
import com.scenesense.analysis.scene.SceneFacts.SceneCategory;
import com.scenesense.analysis.scene.SceneFacts.SubjectKind;
import com.scenesense.photography.PhotographyFixtures;
import com.scenesense.photography.equipment.EquipmentProfile;
import com.scenesense.photography.exposure.ExposureMath;
import com.scenesense.photography.intent.CreativeIntent;
import com.scenesense.photography.model.Notice;
import com.scenesense.photography.model.Recommendation;
import com.scenesense.photography.model.Setting;
import com.scenesense.photography.model.SettingStatus;
import com.scenesense.photography.model.ShutterTarget;
import java.util.List;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/** Each intent's defining behaviour (docs/CREATIVE-INTENTS.md §3, §4). */
class IntentBehaviourTest {

  private final PhotographyEngine engine = PhotographyFixtures.engine();

  private static final EquipmentProfile APS_C_PRIME =
      new EquipmentProfile(apsCCamera(), portraitPrime());
  private static final EquipmentProfile FULL_FRAME_ZOOM =
      new EquipmentProfile(fullFrameCamera(), kitZoom());
  private static final EquipmentProfile APS_C_TELE =
      new EquipmentProfile(apsCCamera(), telephotoZoom());

  /** Bright daylight: about EV 15 at ISO 100. */
  private static final MeterReading SUNNY = MeterReading.of(16, 1 / 125.0, 100);

  private Recommendation recommend(
      SceneFacts facts, EquipmentProfile gear, CreativeIntent intent, MeterReading meter) {
    return engine.recommend(new RecommendationRequest(facts, gear, intent, null, meter));
  }

  private static String code(Recommendation r, Setting setting) {
    return r.setting(setting).code();
  }

  private static List<String> codes(List<Notice> notices) {
    return notices.stream().map(Notice::code).toList();
  }

  private static SceneFacts landscape() {
    return scene(SceneCategory.LANDSCAPE, SubjectKind.LANDSCAPE_FEATURE).build();
  }

  private static SceneFacts portraitScene() {
    return scene(SceneCategory.PORTRAIT, SubjectKind.PERSON).distance(Distance.CLOSE).build();
  }

  @Nested
  class NaturalLandscape {

    @Test
    void usesF8OnApsCAndF11OnFullFrameAtBaseIso() {
      var apsC = recommend(landscape(), apsCKit(), CreativeIntent.NATURAL_LANDSCAPE, null);
      var fullFrame =
          recommend(landscape(), FULL_FRAME_ZOOM, CreativeIntent.NATURAL_LANDSCAPE, null);

      assertThat(code(apsC, Setting.APERTURE)).isEqualTo("8");
      assertThat(code(fullFrame, Setting.APERTURE)).isEqualTo("11");
      assertThat(apsC.setting(Setting.ISO).status()).isEqualTo(SettingStatus.FIXED);
      assertThat(code(apsC, Setting.ISO)).isEqualTo("100");
      assertThat(codes(apsC.equipmentAdvice())).contains("TRIPOD", "POLARISER");
      assertThat(codes(apsC.assumptions())).doesNotContain("INTENT_SCENE_MISMATCH");
    }

    @Test
    void saysSoWhenTheSceneIsNotALandscape() {
      var r = recommend(portraitScene(), apsCKit(), CreativeIntent.NATURAL_LANDSCAPE, null);

      assertThat(code(r, Setting.APERTURE)).isEqualTo("8");
      assertThat(codes(r.assumptions())).first().isEqualTo("INTENT_SCENE_MISMATCH");
    }
  }

  @Nested
  class Portrait {

    @Test
    void usesF28ForOnePersonAndF56ForAGroup() {
      var one = recommend(portraitScene(), APS_C_PRIME, CreativeIntent.PORTRAIT, null);
      var group =
          recommend(
              scene(SceneCategory.GROUP, SubjectKind.PEOPLE).build(),
              APS_C_PRIME,
              CreativeIntent.PORTRAIT,
              null);

      assertThat(code(one, Setting.APERTURE)).isEqualTo("2.8");
      assertThat(code(group, Setting.APERTURE)).isEqualTo("5.6");
      assertThat(code(one, Setting.FOCUS_AREA)).isEqualTo("FACE_EYE_DETECTION");
      assertThat(codes(one.equipmentAdvice())).contains("PORTRAIT_LIGHT");
    }

    @Test
    void neverWiderThanTheLensAndSaysWhy() {
      // The kit zoom's long end opens only to f/5.6.
      var r = recommend(portraitScene(), apsCKit(), CreativeIntent.PORTRAIT, null);

      assertThat(code(r, Setting.APERTURE)).isEqualTo("5.6");
      assertThat(r.setting(Setting.APERTURE).explanation().reason())
          .contains("opens only to f/5.6");
    }

    @Test
    void treatsTheMainSubjectAsThePortraitWithoutAPerson() {
      var r = recommend(landscape(), APS_C_PRIME, CreativeIntent.PORTRAIT, null);

      assertThat(codes(r.assumptions())).contains("INTENT_SCENE_MISMATCH");
    }
  }

  @Nested
  class WideOpenIntents {

    @Test
    void lowLightAndBokehUseTheWidestAperture() {
      var dusk =
          scene(SceneCategory.STREET, SubjectKind.PERSON).light(LightSource.BLUE_HOUR).build();
      for (CreativeIntent intent : List.of(CreativeIntent.LOW_LIGHT, CreativeIntent.BOKEH)) {
        assertThat(code(recommend(dusk, APS_C_PRIME, intent, null), Setting.APERTURE))
            .as(intent.name())
            .isEqualTo("1.8");
        assertThat(code(recommend(dusk, apsCKit(), intent, null), Setting.APERTURE))
            .as(intent.name())
            .isEqualTo("5.6");
      }
    }

    @Test
    void lowLightAllowsMoreIsoThanBalanced() {
      var night =
          scene(SceneCategory.STREET, SubjectKind.PERSON)
              .light(LightSource.NIGHT_ARTIFICIAL)
              .build();
      var lowLight = recommend(night, APS_C_PRIME, CreativeIntent.LOW_LIGHT, null);
      var balanced = recommend(night, APS_C_PRIME, CreativeIntent.BALANCED, null);

      assertThat(Double.parseDouble(lowLight.setting(Setting.ISO).maximum()))
          .isGreaterThan(Double.parseDouble(balanced.setting(Setting.ISO).maximum()));
    }
  }

  @Nested
  class Bokeh {

    @Test
    void keepsTheApertureInBrightLightWithAnNdFilter() {
      var bokeh = recommend(portraitScene(), APS_C_PRIME, CreativeIntent.BOKEH, SUNNY);
      var balanced = recommend(portraitScene(), APS_C_PRIME, CreativeIntent.BALANCED, SUNNY);

      assertThat(code(bokeh, Setting.APERTURE)).isEqualTo("1.8");
      assertThat(bokeh.setting(Setting.SHUTTER_SPEED).status()).isEqualTo(SettingStatus.FIXED);
      assertThat(codes(bokeh.warnings())).contains("ND_FILTER_NEEDED");
      assertThat(codes(bokeh.equipmentAdvice())).contains("ND_FILTER");
      assertThat(exposureWithFilter(bokeh)).isCloseTo(meteredEv(SUNNY), within(0.2));
      // Balanced stops down instead.
      assertThat(code(balanced, Setting.APERTURE)).isNotEqualTo("1.8");
      assertThat(codes(balanced.warnings())).doesNotContain("ND_FILTER_NEEDED");
    }

    @Test
    void warnsAboutBrightLightWithoutAMeterReading() {
      var r = recommend(portraitScene(), APS_C_PRIME, CreativeIntent.BOKEH, null);

      assertThat(codes(r.equipmentAdvice())).contains("ND_FILTER_MAY_BE_NEEDED", "BOKEH_DISTANCE");
    }

    @Test
    void saysSoWhenTheSubjectIsFarAway() {
      var r = recommend(landscape(), APS_C_PRIME, CreativeIntent.BOKEH, null);

      assertThat(codes(r.assumptions())).contains("INTENT_SCENE_MISMATCH");
    }
  }

  @Nested
  class FreezeMotion {

    @Test
    void asksForOneStopFasterThanBalancedInShutterPriority() {
      var walking =
          scene(SceneCategory.SPORTS_ACTION, SubjectKind.PERSON)
              .motion(Motion.MODERATE, Confidence.HIGH)
              .build();
      var freeze = recommend(walking, apsCKit(), CreativeIntent.FREEZE_MOTION, null);
      var balanced = recommend(walking, apsCKit(), CreativeIntent.BALANCED, null);

      assertThat(balanced.shutterFloor().code()).isEqualTo("1/250");
      assertThat(freeze.shutterFloor().code()).isEqualTo("1/500");
      assertThat(code(freeze, Setting.SHOOTING_MODE)).isEqualTo("SHUTTER_PRIORITY");
      assertThat(code(freeze, Setting.FOCUS_MODE)).isEqualTo("CONTINUOUS");
      assertThat(codes(freeze.equipmentAdvice())).contains("BURST", "PREFOCUS");
    }

    @Test
    void guardsAgainstSuddenMovementWhenNothingMoves() {
      var still = scene(SceneCategory.STILL_LIFE, SubjectKind.OBJECT).build();
      var r = recommend(still, apsCKit(), CreativeIntent.FREEZE_MOTION, null);

      assertThat(r.shutterFloor().code()).isEqualTo("1/500");
      assertThat(codes(r.assumptions())).contains("INTENT_SCENE_MISMATCH");
      assertThat(code(r, Setting.FOCUS_MODE)).isEqualTo("CONTINUOUS");
      assertThat(r.setting(Setting.FOCUS_MODE).explanation().reason())
          .contains("can start at any moment");
    }
  }

  @Nested
  class Wildlife {

    @Test
    void wideOpenWithAnimalDetectionAndAssumedMovement() {
      var deer = scene(SceneCategory.WILDLIFE, SubjectKind.ANIMAL).distance(Distance.FAR).build();
      var r = recommend(deer, APS_C_TELE, CreativeIntent.WILDLIFE, null);

      assertThat(code(r, Setting.APERTURE)).isEqualTo("5.6");
      assertThat(code(r, Setting.FOCUS_MODE)).isEqualTo("CONTINUOUS");
      assertThat(code(r, Setting.FOCUS_AREA)).isEqualTo("ANIMAL_DETECTION");
      assertThat(codes(r.assumptions())).contains("INTENT_ASSUMES_MOVEMENT");
      assertThat(codes(r.equipmentAdvice())).contains("BURST", "KEEP_DISTANCE");
    }

    @Test
    void treatsAnyMainSubjectAsWildlife() {
      var r =
          recommend(
              scene(SceneCategory.FOOD, SubjectKind.FOOD).build(),
              APS_C_TELE,
              CreativeIntent.WILDLIFE,
              null);

      assertThat(codes(r.assumptions()))
          .contains("INTENT_SCENE_MISMATCH")
          .doesNotContain("INTENT_ASSUMES_MOVEMENT");
    }
  }

  @Nested
  class MotionBlur {

    private final SceneFacts water =
        scene(SceneCategory.LANDSCAPE, SubjectKind.LANDSCAPE_FEATURE)
            .motion(Motion.SLOW, Confidence.HIGH)
            .build();

    @Test
    void withoutAMeterReadingGivesATargetButNoShutterSpeed() {
      var r = recommend(water, apsCKit(), CreativeIntent.MOTION_BLUR, null);

      assertThat(r.setting(Setting.SHUTTER_SPEED).status())
          .isEqualTo(SettingStatus.REQUIRES_METERING);
      assertThat(code(r, Setting.SHUTTER_SPEED)).isNull();
      assertThat(r.shutterTarget().kind()).isEqualTo(ShutterTarget.Kind.FLOWING);
      assertThat(r.shutterTarget().code()).isEqualTo("0.5\"");
      assertThat(code(r, Setting.SHOOTING_MODE)).isEqualTo("SHUTTER_PRIORITY");
      assertThat(code(r, Setting.ISO)).isEqualTo("100");
      assertThat(codes(r.equipmentAdvice())).contains("TRIPOD", "ND_FILTER_MAY_BE_NEEDED");
      assertThat(
              codes(r.alternatives().stream().map(a -> new Notice(a.code(), a.title())).toList()))
          .containsExactly("MORE_BLUR", "LESS_BLUR");
    }

    @Test
    void inDaylightNarrowsTheApertureThenAddsAnNdFilter() {
      var r = recommend(water, apsCKit(), CreativeIntent.MOTION_BLUR, SUNNY);

      assertThat(r.setting(Setting.SHUTTER_SPEED).status()).isEqualTo(SettingStatus.FIXED);
      assertThat(seconds(code(r, Setting.SHUTTER_SPEED))).isGreaterThanOrEqualTo(0.5 / 1.06);
      assertThat(Double.parseDouble(code(r, Setting.APERTURE))).isGreaterThan(8);
      assertThat(codes(r.warnings())).contains("ND_FILTER_NEEDED");
      assertThat(exposureWithFilter(r)).isCloseTo(meteredEv(SUNNY), within(0.2));
    }

    @Test
    void panningIsHandHeldAndNightLightsAreLong() {
      var cyclist =
          scene(SceneCategory.SPORTS_ACTION, SubjectKind.VEHICLE)
              .motion(Motion.FAST, Confidence.HIGH)
              .build();
      var traffic =
          scene(SceneCategory.CITYSCAPE, SubjectKind.VEHICLE)
              .motion(Motion.FAST, Confidence.HIGH)
              .light(LightSource.NIGHT_ARTIFICIAL)
              .build();
      var panning = recommend(cyclist, apsCKit(), CreativeIntent.MOTION_BLUR, null);
      var trails = recommend(traffic, apsCKit(), CreativeIntent.MOTION_BLUR, null);

      assertThat(panning.shutterTarget().kind()).isEqualTo(ShutterTarget.Kind.PANNING);
      assertThat(panning.shutterTarget().code()).isEqualTo("1/30");
      assertThat(codes(panning.equipmentAdvice())).doesNotContain("TRIPOD");
      assertThat(trails.shutterTarget().kind()).isEqualTo(ShutterTarget.Kind.NIGHT_LIGHTS);
      assertThat(trails.shutterTarget().code()).isEqualTo("4\"");
    }

    @Test
    void otherIntentsHaveNoShutterTarget() {
      assertThat(recommend(water, apsCKit(), CreativeIntent.BALANCED, null).shutterTarget())
          .isNull();
    }

    @Test
    void saysSoWhenNothingMoves() {
      var r = recommend(landscape(), apsCKit(), CreativeIntent.MOTION_BLUR, null);

      assertThat(codes(r.assumptions())).contains("INTENT_SCENE_MISMATCH");
    }
  }

  // --- helpers -----------------------------------------------------------------------------

  private static double meteredEv(MeterReading m) {
    return ExposureMath.ev100(m.aperture().exact(), m.shutter().exact(), m.iso().exact());
  }

  /** The recommended exposure plus the ND filter it assumes, as EV100. */
  private static double exposureWithFilter(Recommendation r) {
    double f = Double.parseDouble(code(r, Setting.APERTURE));
    double t = seconds(code(r, Setting.SHUTTER_SPEED));
    double iso = Double.parseDouble(code(r, Setting.ISO));
    int filterStops =
        r.warnings().stream()
            .filter(n -> n.code().equals("ND_FILTER_NEEDED"))
            .findFirst()
            .map(n -> Integer.parseInt(n.message().replaceAll(".*filter of (\\d+) stop.*", "$1")))
            .orElse(0);
    return ExposureMath.ev100(f, t, iso) + filterStops;
  }

  /** "1/250" or "0.8\"" as seconds. */
  private static double seconds(String label) {
    if (label.startsWith("1/")) {
      return 1 / Double.parseDouble(label.substring(2));
    }
    return Double.parseDouble(label.replace("\"", ""));
  }
}
