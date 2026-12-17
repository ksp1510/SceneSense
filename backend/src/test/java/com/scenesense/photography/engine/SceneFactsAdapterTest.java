package com.scenesense.photography.engine;

import static org.assertj.core.api.Assertions.assertThat;

import com.scenesense.analysis.scene.SceneFacts.Challenge;
import com.scenesense.analysis.scene.SceneFacts.Confidence;
import com.scenesense.analysis.scene.SceneFacts.Motion;
import com.scenesense.analysis.scene.SceneFacts.SceneCategory;
import com.scenesense.analysis.scene.SceneFacts.SubjectKind;
import com.scenesense.photography.PhotographyFixtures;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class SceneFactsAdapterTest {

  @ParameterizedTest
  @CsvSource({
    "STATIONARY,HIGH,STATIONARY",
    "STATIONARY,MEDIUM,STATIONARY",
    "STATIONARY,LOW,SLOW",
    "SLOW,LOW,MODERATE",
    "MODERATE,LOW,FAST",
    "FAST,LOW,FAST",
    "UNPREDICTABLE,LOW,UNPREDICTABLE",
    "UNKNOWN,HIGH,SLOW",
    "UNKNOWN,LOW,SLOW"
  })
  void uncertainMovementIsPlannedOneLevelFaster(
      Motion reported, Confidence confidence, Motion planned) {
    assertThat(SceneFactsAdapter.plannedMotion(reported, confidence)).isEqualTo(planned);
  }

  @Test
  void toleratesARepeatedChallenge() {
    var facts =
        PhotographyFixtures.scene(SceneCategory.LANDSCAPE, SubjectKind.LANDSCAPE_FEATURE)
            .challenges(Challenge.BACKLIGHT, Challenge.BACKLIGHT, Challenge.HAZE_OR_FOG)
            .build();

    assertThat(SceneFactsAdapter.adapt(facts).challenges())
        .containsExactly(Challenge.BACKLIGHT, Challenge.HAZE_OR_FOG);
  }
}
