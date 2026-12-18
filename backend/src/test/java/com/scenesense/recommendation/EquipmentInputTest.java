package com.scenesense.recommendation;

import static org.assertj.core.api.Assertions.assertThat;

import com.scenesense.photography.equipment.SensorFormat;
import com.scenesense.recommendation.CreateRecommendationRequest.CameraInput;
import com.scenesense.recommendation.CreateRecommendationRequest.EquipmentInput;
import com.scenesense.recommendation.CreateRecommendationRequest.LensInput;
import org.junit.jupiter.api.Test;

/** A recommendation names its equipment exactly one way (PHASE-4-PLAN §14.1 S7). */
class EquipmentInputTest {

  private static final CameraInput CAMERA =
      new CameraInput(
          null,
          SensorFormat.FULL_FRAME,
          null,
          100.0,
          51200.0,
          30.0,
          1 / 8000.0,
          null,
          null,
          null,
          null,
          null,
          null);
  private static final LensInput LENS = new LensInput(null, 24.0, 70.0, 2.8, 2.8, 22.0, null);

  private static EquipmentInput input(
      String generic,
      CameraInput camera,
      LensInput lens,
      String saved,
      Integer lensIndex,
      String cameraId,
      String lensId) {
    return new EquipmentInput(generic, camera, lens, saved, lensIndex, cameraId, lensId);
  }

  @Test
  void acceptsEachSourceAlone() {
    assertThat(input("aps-c-kit-zoom", null, null, null, null, null, null).isOneSource()).isTrue();
    assertThat(input(null, CAMERA, LENS, null, null, null, null).isOneSource()).isTrue();
    assertThat(input(null, null, null, "kit", null, null, null).isOneSource()).isTrue();
    assertThat(input(null, null, null, "kit", 2, null, null).isOneSource()).isTrue();
    assertThat(input(null, null, null, null, null, "body", "lens").isOneSource()).isTrue();
  }

  @Test
  void rejectsNoneTwoOrHalfASource() {
    assertThat(input(null, null, null, null, null, null, null).isOneSource()).isFalse();
    assertThat(input("aps-c-kit-zoom", null, null, "kit", null, null, null).isOneSource())
        .isFalse();
    assertThat(input(null, CAMERA, LENS, null, null, "body", "lens").isOneSource()).isFalse();
    assertThat(input(null, CAMERA, null, null, null, null, null).isOneSource()).isFalse();
    assertThat(input(null, null, null, null, null, "body", null).isOneSource()).isFalse();
    assertThat(input(null, null, null, null, null, " ", "lens").isOneSource()).isFalse();
    // A lens position belongs to a saved kit.
    assertThat(input("aps-c-kit-zoom", null, null, null, 1, null, null).isOneSource()).isFalse();
  }
}
