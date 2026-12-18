package com.scenesense.photography.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.scenesense.analysis.scene.SceneFacts;
import com.scenesense.analysis.scene.SceneFacts.SceneCategory;
import com.scenesense.analysis.scene.SceneFacts.SubjectKind;
import com.scenesense.photography.PhotographyFixtures;
import com.scenesense.photography.equipment.CameraSpec;
import com.scenesense.photography.equipment.EquipmentProfile;
import com.scenesense.photography.equipment.GenericEquipment;
import com.scenesense.photography.equipment.GenericProfile;
import com.scenesense.photography.equipment.SpecSource;
import com.scenesense.photography.model.EvidenceSource;
import com.scenesense.photography.model.Notice;
import com.scenesense.photography.model.Recommendation;
import com.scenesense.photography.model.Setting;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The generic equipment data (PHASE-5-PLAN S1) and the evidence it produces (S2). */
class GenericEquipmentTest {

  private final GenericEquipment generic = PhotographyFixtures.loader().genericEquipment();
  private final PhotographyEngine engine = PhotographyFixtures.engine();

  private static final SceneFacts LANDSCAPE =
      PhotographyFixtures.scene(SceneCategory.LANDSCAPE, SubjectKind.LANDSCAPE_FEATURE).build();

  @Test
  void loadsSixGenericProfiles() {
    assertThat(generic.version()).isEqualTo(1);
    assertThat(generic.profiles())
        .extracting(GenericProfile::id)
        .containsExactly(
            "full-frame-standard-zoom",
            "full-frame-50mm-prime",
            "aps-c-kit-zoom",
            "aps-c-telephoto-zoom",
            "aps-c-35mm-prime",
            "four-thirds-kit-zoom");
    assertThat(generic.basis()).isNotEmpty();
  }

  @Test
  void genericCamerasUseTheConservativeFloor() {
    GenericEquipment.Capabilities base = generic.baseCapabilities();
    assertThat(generic.profiles())
        .allSatisfy(p -> {
          CameraSpec c = p.camera();
          assertThat(c.source()).isEqualTo(SpecSource.GENERIC);
          assertThat(p.lens().source()).isEqualTo(SpecSource.GENERIC);
          assertThat(c.isoMinimum()).isEqualTo(200);
          assertThat(c.isoMaximum()).isEqualTo(6400);
          assertThat(c.slowestShutterSeconds()).isEqualTo(30);
          assertThat(c.fastestShutterSeconds()).isEqualTo(1 / 4000.0);
          assertThat(c.focusAreas()).isEqualTo(base.focusAreas());
          assertThat(c.meteringModes()).isEqualTo(base.meteringModes());
          assertThat(c.supportsBracketing()).isFalse();
          assertThat(c.bodyStabilisation().ratedStops()).isNull();
        });
  }

  @Test
  void aProfileMustBeMarkedGeneric() {
    GenericProfile kit = generic.profile("aps-c-kit-zoom").orElseThrow();
    assertThatThrownBy(() ->
            new GenericProfile("x-profile", "X", "X", PhotographyFixtures.apsCCamera(), kit.lens()))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("GENERIC");
  }

  @Test
  void everyGenericProfileGivesSettingsMarkedAsGeneric() {
    for (GenericProfile profile : generic.profiles()) {
      Recommendation r =
          engine.recommend(
              new RecommendationRequest(LANDSCAPE, profile.equipment(), null, null, null));

      assertThat(r.settings())
          .as(profile.id())
          .allSatisfy(s -> assertThat(s.evidence()).doesNotContain(EvidenceSource.EQUIPMENT_SPEC));
      assertThat(r.setting(Setting.APERTURE).evidence()).contains(EvidenceSource.GENERIC_PROFILE);
      assertThat(r.assumptions()).extracting(Notice::code).contains("GENERIC_EQUIPMENT");
    }
  }

  @Test
  void mixedSourcesCarryBothEvidences() {
    CameraSpec userCamera = PhotographyFixtures.apsCCamera();
    userCamera =
        new CameraSpec(
            "Your camera",
            SpecSource.USER_INPUT,
            userCamera.sensorFormat(),
            null,
            "Not specified",
            userCamera.isoMinimum(),
            userCamera.isoMaximum(),
            userCamera.slowestShutterSeconds(),
            userCamera.fastestShutterSeconds(),
            userCamera.exposureModes(),
            userCamera.focusModes(),
            userCamera.focusAreas(),
            userCamera.meteringModes(),
            userCamera.bodyStabilisation(),
            true,
            false);
    EquipmentProfile mixed =
        new EquipmentProfile(userCamera, generic.profile("aps-c-kit-zoom").orElseThrow().lens());

    Recommendation r =
        engine.recommend(new RecommendationRequest(LANDSCAPE, mixed, null, null, null));

    assertThat(r.setting(Setting.APERTURE).evidence())
        .contains(EvidenceSource.USER_INPUT, EvidenceSource.GENERIC_PROFILE)
        .doesNotContain(EvidenceSource.EQUIPMENT_SPEC);
  }

  @Test
  void onlyManufacturerDataCountsAsEquipmentSpecification() {
    assertThat(List.of(SpecSource.values()).stream().map(ResolvedEquipment::evidenceFor).toList())
        .containsExactly(
            EvidenceSource.EQUIPMENT_SPEC,
            EvidenceSource.UNVERIFIED_EQUIPMENT_SPEC,
            EvidenceSource.USER_INPUT,
            EvidenceSource.GENERIC_PROFILE,
            EvidenceSource.GENERIC_PROFILE);
  }
}
