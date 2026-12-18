package com.scenesense.photography.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.scenesense.analysis.scene.SceneFacts.Motion;
import com.scenesense.analysis.scene.SceneFacts.SceneCategory;
import com.scenesense.photography.PhotographyFixtures;
import com.scenesense.photography.intent.CreativeIntent;
import com.scenesense.photography.intent.IntentCatalog;
import com.scenesense.photography.intent.IntentProfile;
import com.scenesense.photography.intent.UnconfiguredIntentException;
import java.util.EnumSet;
import java.util.List;
import org.junit.jupiter.api.Test;

class PhotographyDataLoaderTest {

  private final PhotographyDataLoader loader = PhotographyFixtures.loader();

  @Test
  void loadsBalancedAsTheDefaultAndMaximumSharpness() {
    IntentCatalog catalog = loader.intents();

    assertThat(catalog.defaultProfile().intentId()).isEqualTo(CreativeIntent.BALANCED);
    assertThat(catalog.isConfigured(CreativeIntent.MAXIMUM_SHARPNESS)).isTrue();
    assertThat(catalog.all()).allSatisfy(p -> assertThat(p.priorities().sumsToOne()).isTrue());
    assertThat(catalog.all()).allSatisfy(p -> assertThat(p.version()).isEqualTo(1));
  }

  @Test
  void balancedWeightsMatchTheBalancedSpecification() {
    var weights = loader.intents().get(CreativeIntent.BALANCED).priorities();

    assertThat(weights.subjectSharpness()).isEqualTo(0.30);
    assertThat(weights.exposurePreservation()).isEqualTo(0.25);
    assertThat(weights.depthOfField()).isEqualTo(0.20);
    assertThat(weights.noiseControl()).isEqualTo(0.15);
    assertThat(weights.naturalColor()).isEqualTo(0.10);
  }

  @Test
  void maximumSharpnessIsStricterThanBalanced() {
    IntentCatalog catalog = loader.intents();
    IntentProfile balanced = catalog.get(CreativeIntent.BALANCED);
    IntentProfile sharp = catalog.get(CreativeIntent.MAXIMUM_SHARPNESS);

    assertThat(sharp.shakeMultiplier()).isGreaterThan(balanced.shakeMultiplier());
    assertThat(sharp.iso().ceilingStops()).isLessThan(balanced.iso().ceilingStops());
    assertThat(sharp.apertureStrategy()).isEqualTo(IntentProfile.ApertureStrategy.LENS_SWEET_SPOT);
    assertThat(sharp.prefersTripod()).isTrue();
  }

  @Test
  void everyIntentIsConfigured() {
    IntentCatalog catalog = loader.intents();
    for (CreativeIntent intent : CreativeIntent.values()) {
      assertThat(catalog.isConfigured(intent)).as(intent.name()).isTrue();
      assertThat(catalog.get(intent).intentId()).isEqualTo(intent);
    }
  }

  @Test
  void aCatalogueWithoutAnIntentRefusesIt() {
    IntentCatalog catalog =
        loader.intents(
            List.of(
                "photography/intents/balanced.v1.json",
                "photography/intents/maximum-sharpness.v1.json"));
    var unconfigured =
        EnumSet.complementOf(EnumSet.of(CreativeIntent.BALANCED, CreativeIntent.MAXIMUM_SHARPNESS));

    assertThat(unconfigured).hasSize(7);
    for (CreativeIntent intent : unconfigured) {
      assertThat(catalog.isConfigured(intent)).isFalse();
      assertThatThrownBy(() -> catalog.get(intent))
          .isInstanceOf(UnconfiguredIntentException.class)
          .hasMessageContaining(intent.name());
    }
  }

  @Test
  void heuristicsCoverEveryMotionLevelAndSceneWithReasons() {
    PhotographyHeuristics heuristics = loader.heuristics();

    assertThat(heuristics.version()).isEqualTo(1);
    assertThat(heuristics.sceneApertureTargets()).containsKeys(SceneCategory.values());
    assertThat(heuristics.motionShutter())
        .containsKeys(Motion.SLOW, Motion.MODERATE, Motion.FAST, Motion.UNPREDICTABLE);
    // Faster movement never needs a slower shutter speed.
    var m = heuristics.motionShutter();
    assertThat(m.get(Motion.SLOW).seconds())
        .isGreaterThanOrEqualTo(m.get(Motion.MODERATE).seconds());
    assertThat(m.get(Motion.MODERATE).seconds())
        .isGreaterThanOrEqualTo(m.get(Motion.FAST).seconds());
    assertThat(heuristics.fastBirdShutter().seconds())
        .isLessThanOrEqualTo(m.get(Motion.FAST).seconds());
  }

  @Test
  void rejectsAnUnknownFieldInADataFile() {
    assertThatThrownBy(() ->
            loader.intents(
                List.of(
                    "photography/intents/balanced.v1.json", "photography-test/unknown-field.json")))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("unknown-field.json");
  }

  @Test
  void rejectsWeightsThatDoNotSumToOne() {
    assertThatThrownBy(() ->
            loader.intents(
                List.of(
                    "photography/intents/balanced.v1.json", "photography-test/bad-weights.json")))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("bad-weights.json");
  }

  @Test
  void rejectsAMissingFileAndAMissingDefault() {
    assertThatThrownBy(() -> loader.intents(List.of("photography/intents/nope.json")))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("Missing");
    assertThatThrownBy(
            () -> loader.intents(List.of("photography/intents/maximum-sharpness.v1.json")))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("BALANCED");
  }

  @Test
  void rejectsADuplicateIntent() {
    assertThatThrownBy(() ->
            loader.intents(
                List.of(
                    "photography/intents/balanced.v1.json",
                    "photography/intents/balanced.v1.json")))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("twice");
  }
}
