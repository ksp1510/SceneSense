package com.scenesense.photography.engine;

import static com.scenesense.photography.PhotographyFixtures.apsCCamera;
import static com.scenesense.photography.PhotographyFixtures.apsCKit;
import static com.scenesense.photography.PhotographyFixtures.fullFrameCamera;
import static com.scenesense.photography.PhotographyFixtures.portraitPrime;
import static com.scenesense.photography.PhotographyFixtures.scene;
import static com.scenesense.photography.PhotographyFixtures.telephotoZoom;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.scenesense.analysis.scene.SceneFacts;
import com.scenesense.analysis.scene.SceneFacts.Challenge;
import com.scenesense.analysis.scene.SceneFacts.Confidence;
import com.scenesense.analysis.scene.SceneFacts.LightSource;
import com.scenesense.analysis.scene.SceneFacts.Motion;
import com.scenesense.analysis.scene.SceneFacts.SceneCategory;
import com.scenesense.analysis.scene.SceneFacts.SubjectKind;
import com.scenesense.photography.PhotographyFixtures;
import com.scenesense.photography.equipment.EquipmentProfile;
import com.scenesense.photography.intent.CreativeIntent;
import com.scenesense.photography.intent.UnconfiguredIntentException;
import com.scenesense.photography.model.EvidenceSource;
import com.scenesense.photography.model.Notice;
import com.scenesense.photography.model.Recommendation;
import com.scenesense.photography.model.Setting;
import com.scenesense.photography.model.SettingRecommendation;
import com.scenesense.photography.model.SettingStatus;
import com.scenesense.photography.model.ShutterFloor;
import java.util.List;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class PhotographyEngineTest {

  private final PhotographyEngine engine = PhotographyFixtures.engine();

  /** TDD §6.3: mountain landscape, bright sky and dark foreground, APS-C body with a 16–50 mm. */
  private static SceneFacts mountainLandscape() {
    return scene(SceneCategory.LANDSCAPE, SubjectKind.LANDSCAPE_FEATURE)
        .light(LightSource.DIRECT_SUN)
        .challenges(Challenge.HIGH_DYNAMIC_RANGE)
        .build();
  }

  private static SceneFacts portrait() {
    return scene(SceneCategory.PORTRAIT, SubjectKind.PERSON)
        .motion(Motion.SLOW, Confidence.HIGH)
        .light(LightSource.OPEN_SHADE)
        .build();
  }

  private static SceneFacts birdInFlight() {
    return scene(SceneCategory.WILDLIFE, SubjectKind.BIRD)
        .motion(Motion.FAST, Confidence.HIGH)
        .light(LightSource.OVERCAST)
        .build();
  }

  private Recommendation recommend(SceneFacts facts, EquipmentProfile gear, CreativeIntent intent) {
    return engine.recommend(new RecommendationRequest(facts, gear, intent, null, null));
  }

  private static String codes(java.util.List<Notice> notices) {
    return String.join(",", notices.stream().map(Notice::code).toList());
  }

  @Nested
  class TddExample {

    private final Recommendation r = recommend(mountainLandscape(), apsCKit(), null);

    @Test
    void usesBalancedByDefaultAndRecordsVersions() {
      assertThat(r.intent()).isEqualTo(CreativeIntent.BALANCED);
      assertThat(r.intentVersion()).isEqualTo(1);
      assertThat(r.heuristicsVersion()).isEqualTo(1);
      assertThat(r.engineVersion()).isEqualTo(PhotographyEngine.VERSION);
    }

    @Test
    void matchesTheTddRecommendation() {
      assertThat(r.setting(Setting.SHOOTING_MODE).code()).isEqualTo("APERTURE_PRIORITY");
      assertThat(r.setting(Setting.APERTURE).display()).isEqualTo("f/8");
      assertThat(r.setting(Setting.APERTURE).status()).isEqualTo(SettingStatus.FIXED);
      assertThat(r.setting(Setting.ISO).status()).isEqualTo(SettingStatus.RANGE);
      assertThat(r.setting(Setting.ISO).display()).isEqualTo("ISO 100–400");
      assertThat(r.setting(Setting.FOCUS_MODE).code()).isEqualTo("SINGLE");
      assertThat(r.setting(Setting.METERING).code()).isEqualTo("EVALUATIVE");
      assertThat(r.setting(Setting.WHITE_BALANCE).code()).isEqualTo("DAYLIGHT");
      assertThat(codes(r.equipmentAdvice())).contains("BRACKETING");
    }

    @Test
    void explanationsDescribeTheValueActuallyChosen() {
      // The mock camera has no highlight-weighted metering, so the fallback is explained.
      assertThat(r.setting(Setting.METERING).explanation().reason()).contains("histogram");
      assertThat(r.setting(Setting.FOCUS_AREA).explanation().adjustment())
          .doesNotContain("switch to a single point");
    }

    @Test
    void neverInventsAShutterSpeed() {
      SettingRecommendation shutter = r.setting(Setting.SHUTTER_SPEED);

      assertThat(shutter.status()).isEqualTo(SettingStatus.REQUIRES_METERING);
      assertThat(shutter.code()).isNull();
      assertThat(shutter.display()).doesNotContainPattern("\\d");
      assertThat(shutter.evidence()).doesNotContain(EvidenceSource.USER_METER_READING);
    }

    @Test
    void givesTheShutterFloorAsASeparateConstraint() {
      // 50 mm assumed × 1.5 crop = 75 mm equivalent, unstabilised: 1/75 rounds up to 1/80.
      ShutterFloor floor = r.shutterFloor();

      assertThat(floor.display()).isEqualTo("1/80 s");
      assertThat(floor.cause()).isEqualTo(ShutterFloor.Cause.CAMERA_SHAKE);
      assertThat(floor.handheldOnly()).isTrue();
    }

    @Test
    void exposureCompensationIsADirectionWithoutANumber() {
      SettingRecommendation ec = r.setting(Setting.EXPOSURE_COMPENSATION);

      assertThat(ec.status()).isEqualTo(SettingStatus.REQUIRES_METERING);
      assertThat(ec.display()).contains("highlights").doesNotContainPattern("\\d");
    }

    @Test
    void recordsItsAssumptions() {
      assertThat(codes(r.assumptions())).contains("FOCAL_LENGTH_ASSUMED", "MOCK_EQUIPMENT");
      assertThat(r.warnings()).isEmpty();
    }

    @Test
    void everySettingIsExplained() {
      assertThat(r.settings()).hasSize(Setting.values().length);
      assertThat(r.settings())
          .allSatisfy(s -> {
            assertThat(s.explanation().reason()).isNotBlank();
            assertThat(s.explanation().expectedResult()).isNotBlank();
            assertThat(s.explanation().tradeOffs()).isNotBlank();
            assertThat(s.explanation().adjustment()).isNotBlank();
          });
    }

    @Test
    void offersAlternativesWithoutAMeterReading() {
      assertThat(r.alternatives()).isNotEmpty().allSatisfy(a -> assertThat(a.score()).isNull());
      // A stop narrower than f/8 is f/11, past the APS-C diffraction cap (about f/10).
      assertThat(r.alternatives())
          .extracting("code")
          .contains("FASTER_SHUTTER")
          .doesNotContain("MORE_DEPTH");
    }

    @Test
    void offersMoreDepthWhereDiffractionAllowsIt() {
      var fullFrame =
          recommend(
              mountainLandscape(),
              new EquipmentProfile(fullFrameCamera(), PhotographyFixtures.kitZoom()),
              null);
      assertThat(fullFrame.alternatives())
          .extracting("settings")
          .contains("f/11, one stop narrower");
    }
  }

  @Nested
  class MaximumSharpness {

    private final Recommendation balanced =
        recommend(mountainLandscape(), apsCKit(), CreativeIntent.BALANCED);
    private final Recommendation sharp =
        recommend(mountainLandscape(), apsCKit(), CreativeIntent.MAXIMUM_SHARPNESS);

    @Test
    void usesTheSweetSpotCappedByDiffraction() {
      // At 50 mm the lens opens to f/5.6; two stops narrower is f/11, but on APS-C diffraction
      // softens beyond about f/16 ÷ 1.5 ≈ f/10.
      assertThat(sharp.setting(Setting.APERTURE).display()).isEqualTo("f/10");
      assertThat(sharp.setting(Setting.APERTURE).explanation().reason()).contains("diffraction");
      assertThat(sharp.setting(Setting.SHOOTING_MODE).explanation().adjustment())
          .contains("tripod")
          .doesNotContain("raise ISO");
    }

    @Test
    void sweetSpotAtTheWideEndIsNarrowerThanTheDepthTargetOnlyWhenTheLensIsSlow() {
      // At 16 mm the lens opens to f/3.5; two stops narrower is f/7.1, below the landscape's f/8.
      var r =
          engine.recommend(
              new RecommendationRequest(
                  mountainLandscape(), apsCKit(), CreativeIntent.MAXIMUM_SHARPNESS, 16.0, null));
      assertThat(r.setting(Setting.APERTURE).display()).isEqualTo("f/8");
      assertThat(codes(r.assumptions())).doesNotContain("FOCAL_LENGTH_ASSUMED");
    }

    @Test
    void holdsBaseIsoInsteadOfARange() {
      assertThat(sharp.setting(Setting.ISO).status()).isEqualTo(SettingStatus.FIXED);
      assertThat(sharp.setting(Setting.ISO).display()).isEqualTo("ISO 100");
      assertThat(balanced.setting(Setting.ISO).status()).isEqualTo(SettingStatus.RANGE);
    }

    @Test
    void demandsAFasterHandheldShutterSpeed() {
      // Twice the reciprocal rule: 1/(50 × 1.5 × 2) = 1/150, rounded up to 1/160.
      assertThat(sharp.shutterFloor().display()).isEqualTo("1/160 s");
      assertThat(balanced.shutterFloor().display()).isEqualTo("1/80 s");
    }

    @Test
    void advisesATripodForAStillSubject() {
      assertThat(codes(sharp.equipmentAdvice())).contains("TRIPOD");
      assertThat(
              sharp.equipmentAdvice().stream()
                  .filter(n -> n.code().equals("TRIPOD"))
                  .findFirst()
                  .orElseThrow()
                  .message())
          .contains("self-timer");
      assertThat(codes(balanced.equipmentAdvice())).doesNotContain("TRIPOD");
    }

    @Test
    void stillRespectsSubjectMotion() {
      var r =
          recommend(
              birdInFlight(),
              new EquipmentProfile(apsCCamera(), telephotoZoom()),
              CreativeIntent.MAXIMUM_SHARPNESS);

      // One stop down from f/5.6, not two, and the bird's 1/2000 s floor stands.
      assertThat(r.setting(Setting.APERTURE).display()).isEqualTo("f/8");
      assertThat(r.shutterFloor().display()).isEqualTo("1/2000 s");
      assertThat(r.shutterFloor().cause()).isEqualTo(ShutterFloor.Cause.SUBJECT_MOTION);
      assertThat(r.setting(Setting.ISO).display()).isEqualTo("ISO 100–800");
      assertThat(codes(r.equipmentAdvice())).doesNotContain("TRIPOD");
    }

    @Test
    void weightsDetailOverColour() {
      assertThat(sharp.priorities().subjectSharpness())
          .isGreaterThan(balanced.priorities().subjectSharpness());
      assertThat(sharp.priorities().naturalColor())
          .isLessThan(balanced.priorities().naturalColor());
    }
  }

  @Nested
  class BalancedAdaptsToTheScene {

    private final Recommendation landscape = recommend(mountainLandscape(), apsCKit(), null);
    private final Recommendation portrait =
        recommend(portrait(), new EquipmentProfile(fullFrameCamera(), portraitPrime()), null);
    private final Recommendation bird =
        recommend(birdInFlight(), new EquipmentProfile(apsCCamera(), telephotoZoom()), null);

    @Test
    void aperturesDiffer() {
      assertThat(landscape.setting(Setting.APERTURE).display()).isEqualTo("f/8");
      assertThat(portrait.setting(Setting.APERTURE).display()).isEqualTo("f/2.8");
      assertThat(bird.setting(Setting.APERTURE).display()).isEqualTo("f/5.6");
    }

    @Test
    void portraitUsesEyeDetectionAndContinuousFocus() {
      assertThat(portrait.setting(Setting.FOCUS_AREA).code()).isEqualTo("FACE_EYE_DETECTION");
      assertThat(portrait.setting(Setting.FOCUS_MODE).code()).isEqualTo("CONTINUOUS");
      assertThat(portrait.setting(Setting.WHITE_BALANCE).code()).isEqualTo("SHADE");
      assertThat(portrait.shutterFloor().display()).isEqualTo("1/125 s");
      assertThat(portrait.setting(Setting.ISO).display()).isEqualTo("ISO 100–1600");
      assertThat(codes(portrait.assumptions())).doesNotContain("FOCAL_LENGTH_ASSUMED");
    }

    @Test
    void birdInFlightPrioritisesShutterSpeed() {
      assertThat(bird.setting(Setting.SHOOTING_MODE).code()).isEqualTo("SHUTTER_PRIORITY");
      assertThat(bird.setting(Setting.FOCUS_AREA).code()).isEqualTo("ANIMAL_DETECTION");
      assertThat(bird.setting(Setting.FOCUS_MODE).code()).isEqualTo("CONTINUOUS");
      assertThat(bird.shutterFloor().display()).isEqualTo("1/2000 s");
      assertThat(bird.shutterFloor().cause()).isEqualTo(ShutterFloor.Cause.SUBJECT_MOTION);
      assertThat(bird.shutterFloor().handheldOnly()).isFalse();
    }

    @Test
    void weightsFollowTheScene() {
      assertThat(bird.priorities().subjectSharpness())
          .isGreaterThan(landscape.priorities().subjectSharpness());
      assertThat(landscape.priorities().depthOfField())
          .isGreaterThan(bird.priorities().depthOfField());
      assertThat(landscape.priorities().sumsToOne()).isTrue();
      assertThat(bird.priorities().sumsToOne()).isTrue();
    }

    @Test
    void lowConfidenceMovementIsMoreConservative() {
      var unsure =
          recommend(
              scene(SceneCategory.PORTRAIT, SubjectKind.PERSON)
                  .motion(Motion.SLOW, Confidence.LOW)
                  .light(LightSource.OPEN_SHADE)
                  .build(),
              new EquipmentProfile(fullFrameCamera(), portraitPrime()),
              null);

      assertThat(unsure.shutterFloor().display()).isEqualTo("1/250 s");
      assertThat(codes(unsure.assumptions())).contains("MOVEMENT_ASSUMED_FASTER");
    }

    @Test
    void unknownMovementIsTreatedAsSlowMovement() {
      var r =
          recommend(
              scene(SceneCategory.STREET, SubjectKind.PERSON)
                  .motion(Motion.UNKNOWN, Confidence.LOW)
                  .build(),
              apsCKit(),
              null);
      assertThat(r.shutterFloor().cause()).isEqualTo(ShutterFloor.Cause.SUBJECT_MOTION);
      assertThat(r.setting(Setting.FOCUS_MODE).code()).isEqualTo("CONTINUOUS");
    }

    @Test
    void backlitSubjectMetersOnTheSubject() {
      var r =
          recommend(
              scene(SceneCategory.PORTRAIT, SubjectKind.PERSON)
                  .challenges(Challenge.BACKLIGHT)
                  .build(),
              apsCKit(),
              null);
      assertThat(r.setting(Setting.METERING).code()).isEqualTo("SPOT");
      assertThat(r.setting(Setting.EXPOSURE_COMPENSATION).display()).contains("increase");
    }
  }

  @Nested
  class Equipment {

    @Test
    void variableApertureZoomUsesTheTeleValueBetweenTheEnds() {
      var r = engine.recommend(new RecommendationRequest(portrait(), apsCKit(), null, 30.0, null));
      // f/2.8 wanted; at 30 mm on a 3.5–5.6 zoom, the long-end f/5.6 is assumed.
      assertThat(r.setting(Setting.APERTURE).display()).isEqualTo("f/5.6");
      assertThat(codes(r.assumptions())).contains("VARIABLE_APERTURE_ASSUMED");
    }

    @Test
    void wideEndUsesTheWideMaximumAperture() {
      var r = engine.recommend(new RecommendationRequest(portrait(), apsCKit(), null, 16.0, null));
      assertThat(r.setting(Setting.APERTURE).display()).isEqualTo("f/3.5");
      assertThat(codes(r.assumptions())).doesNotContain("VARIABLE_APERTURE_ASSUMED");
    }

    @Test
    void stabilisationRelaxesTheShakeFloorButIsCapped() {
      // 100–400 mm at 400 mm on APS-C: 600 mm equivalent; unrated stabilisation credits 2 stops,
      // so 4/600 s ≈ 1/150, rounded up to 1/160.
      var r =
          recommend(mountainLandscape(), new EquipmentProfile(apsCCamera(), telephotoZoom()), null);
      assertThat(r.shutterFloor().display()).isEqualTo("1/160 s");
      assertThat(r.shutterFloor().explanation()).contains("stabilisation");
    }

    @Test
    void refusesAFocalLengthOutsideTheLens() {
      assertThatThrownBy(() -> new RecommendationRequest(portrait(), apsCKit(), null, 85.0, null))
          .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void refusesAnUnconfiguredIntent() {
      var loader = PhotographyFixtures.loader();
      var balancedOnly =
          new PhotographyEngine(
              loader.intents(List.of("photography/intents/balanced.v1.json")), loader.heuristics());
      assertThatThrownBy(() ->
              balancedOnly.recommend(
                  new RecommendationRequest(
                      portrait(), apsCKit(), CreativeIntent.BOKEH, null, null)))
          .isInstanceOf(UnconfiguredIntentException.class);
    }
  }

  @Test
  void nightSkyLimitsTheExposureEvenOnATripod() {
    var sky =
        scene(SceneCategory.NIGHT_SKY, SubjectKind.SKY)
            .light(LightSource.NIGHT_NATURAL)
            .challenges(Challenge.LOW_LIGHT)
            .build();
    var r = engine.recommend(new RecommendationRequest(sky, apsCKit(), null, 16.0, null));

    assertThat(r.shutterFloor().handheldOnly()).isTrue();
    assertThat(r.shutterFloor().tripodLimit()).isEqualTo("20 s");
    assertThat(r.shutterFloor().explanation()).contains("trails");
    assertThat(codes(r.equipmentAdvice())).contains("TRIPOD");
  }

  @Test
  void stillPersonHasASubjectLimitButALandscapeDoesNot() {
    var person =
        recommend(scene(SceneCategory.PORTRAIT, SubjectKind.PERSON).build(), apsCKit(), null);
    var landscape = recommend(mountainLandscape(), apsCKit(), null);

    assertThat(person.shutterFloor().tripodLimit()).isEqualTo("1/60 s");
    assertThat(landscape.shutterFloor().tripodLimit()).isNull();
  }

  @Test
  void unusableImageWarnsFirst() {
    var r =
        recommend(
            scene(SceneCategory.OTHER, SubjectKind.NONE_CLEAR).unusable().build(), apsCKit(), null);
    assertThat(r.warnings()).isNotEmpty();
    assertThat(r.warnings().getFirst().code()).isEqualTo("IMAGE_NOT_USABLE");
  }

  @Test
  void isDeterministic() {
    assertThat(recommend(birdInFlight(), apsCKit(), null))
        .isEqualTo(recommend(birdInFlight(), apsCKit(), null));
  }
}
