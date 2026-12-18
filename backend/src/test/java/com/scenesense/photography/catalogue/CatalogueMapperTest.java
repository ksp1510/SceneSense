package com.scenesense.photography.catalogue;

import static com.scenesense.photography.PhotographyFixtures.scene;
import static org.assertj.core.api.Assertions.assertThat;

import com.scenesense.analysis.scene.SceneFacts.Confidence;
import com.scenesense.analysis.scene.SceneFacts.LightSource;
import com.scenesense.analysis.scene.SceneFacts.Motion;
import com.scenesense.analysis.scene.SceneFacts.SceneCategory;
import com.scenesense.analysis.scene.SceneFacts.SubjectKind;
import com.scenesense.photography.PhotographyFixtures;
import com.scenesense.photography.engine.MeterReading;
import com.scenesense.photography.engine.PhotographyEngine;
import com.scenesense.photography.engine.RecommendationRequest;
import com.scenesense.photography.equipment.EquipmentDetails;
import com.scenesense.photography.equipment.EquipmentDetails.CameraField;
import com.scenesense.photography.equipment.EquipmentProfile;
import com.scenesense.photography.equipment.SensorFormat;
import com.scenesense.photography.equipment.SpecSource;
import com.scenesense.photography.equipment.Stabilisation;
import com.scenesense.photography.intent.CreativeIntent;
import com.scenesense.photography.model.EvidenceSource;
import com.scenesense.photography.model.Notice;
import com.scenesense.photography.model.Recommendation;
import com.scenesense.photography.model.Setting;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Catalogue entries in the engine (PHASE-4-PLAN §4.3, D6, D8). Example data only. */
class CatalogueMapperTest {

  private final Catalogue catalogue = CatalogueFixtures.catalogue();
  private final CatalogueMapper mapper =
      new CatalogueMapper(PhotographyFixtures.loader().genericEquipment());
  private final PhotographyEngine engine = PhotographyFixtures.engine();

  private EquipmentProfile profile(String cameraId, String lensId) {
    var camera = catalogue.camera(cameraId, true).orElseThrow();
    var lens = catalogue.lens(lensId, true).orElseThrow();
    return mapper.profile(catalogue.pairing(camera, lens, true).orElseThrow());
  }

  private Recommendation recommend(EquipmentProfile gear, MeterReading meter) {
    return engine.recommend(
        new RecommendationRequest(
            scene(SceneCategory.LANDSCAPE, SubjectKind.LANDSCAPE_FEATURE).build(),
            gear,
            null,
            null,
            meter));
  }

  private static List<String> codes(List<Notice> notices) {
    return notices.stream().map(Notice::code).toList();
  }

  private static com.scenesense.photography.equipment.LensSpec userLens(String mount) {
    return new com.scenesense.photography.equipment.LensSpec(
        "Old prime",
        com.scenesense.photography.equipment.SpecSource.USER_INPUT,
        mount,
        50,
        50,
        1.8,
        1.8,
        22,
        com.scenesense.photography.equipment.Stabilisation.UNKNOWN);
  }

  @Test
  void aBodyWithTheUsersOwnLensKeepsTheBodysValuesAndFormat() {
    var body = catalogue.camera("example-full-frame-body", false).orElseThrow();
    var mount = catalogue.mount(body.mount().lensMount()).orElseThrow();
    var gear = mapper.profile(body, mount, userLens(mount.id()));

    assertThat(gear.camera().source())
        .isEqualTo(com.scenesense.photography.equipment.SpecSource.MANUFACTURER_VERIFIED);
    assertThat(gear.camera().sensorFormat()).isEqualTo(body.sensor().format());
    assertThat(gear.lens().source())
        .isEqualTo(com.scenesense.photography.equipment.SpecSource.USER_INPUT);
    // The lens's coverage isn't known, so the body never crops for it.
    assertThat(gear.details().cropMode()).isFalse();
    var r = recommend(gear, null);
    assertThat(codes(r.assumptions())).doesNotContain("GENERIC_EQUIPMENT", "CROP_MODE");
  }

  @Test
  void theUsersOwnLensMustCarryTheBodysMount() {
    var body = catalogue.camera("example-full-frame-body", false).orElseThrow();
    var mount = catalogue.mount(body.mount().lensMount()).orElseThrow();
    org.assertj.core.api.Assertions.assertThatThrownBy(
            () -> mapper.profile(body, mount, userLens("Not specified")))
        .isInstanceOf(IllegalArgumentException.class);
    var compact = catalogue.camera("example-compact", false).orElseThrow();
    org.assertj.core.api.Assertions.assertThatThrownBy(
            () -> mapper.profile(compact, mount, userLens(mount.id())))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void aVerifiedPairingIsAManufacturerSpecification() {
    var gear = profile("example-full-frame-body", "example-full-frame-zoom");

    assertThat(gear.camera().source()).isEqualTo(SpecSource.MANUFACTURER_VERIFIED);
    assertThat(gear.lens().source()).isEqualTo(SpecSource.MANUFACTURER_VERIFIED);
    assertThat(gear.camera().name()).isEqualTo("Canon Example Full-Frame Body");
    assertThat(gear.camera().isoMinimum()).isEqualTo(100);
    assertThat(gear.camera().isoMaximum()).isEqualTo(25600);
    assertThat(gear.camera().fastestShutterSeconds()).isEqualTo(1 / 8000.0);
    assertThat(gear.camera().bodyStabilisation()).isEqualTo(Stabilisation.rated(7));
    assertThat(gear.lens().stabilisation()).isEqualTo(Stabilisation.rated(5));
    assertThat(gear.details().filledFromGeneric()).isEmpty();
    assertThat(gear.details().cropMode()).isFalse();

    var r = recommend(gear, null);
    assertThat(r.setting(Setting.APERTURE).evidence())
        .contains(EvidenceSource.EQUIPMENT_SPEC)
        .doesNotContain(EvidenceSource.GENERIC_PROFILE, EvidenceSource.UNVERIFIED_EQUIPMENT_SPEC);
    assertThat(codes(r.assumptions()))
        .doesNotContain(
            "GENERIC_EQUIPMENT",
            "UNVERIFIED_EQUIPMENT",
            "EQUIPMENT_VALUES_FILLED",
            "CROP_MODE",
            "ELECTRONIC_SHUTTER_ONLY");
  }

  @Test
  void valuesTheManufacturerDoesNotStateComeFromTheGenericFloorAndSaySo() {
    var gear = profile("example-sparse-body", "example-full-frame-zoom");
    var generic = PhotographyFixtures.loader().genericEquipment();
    var floor =
        generic.profiles().stream()
            .filter(p -> p.camera().sensorFormat() == SensorFormat.FULL_FRAME)
            .findFirst()
            .orElseThrow()
            .camera();

    // Stated: kept. Not stated: the floor, recorded.
    assertThat(gear.camera().isoMinimum()).isEqualTo(100);
    assertThat(gear.camera().isoMaximum()).isEqualTo(floor.isoMaximum());
    assertThat(gear.camera().fastestShutterSeconds()).isEqualTo(floor.fastestShutterSeconds());
    assertThat(gear.camera().supportsRaw()).isFalse();
    assertThat(gear.camera().bodyStabilisation()).isEqualTo(Stabilisation.UNKNOWN);
    assertThat(gear.details().filledFromGeneric())
        .containsExactlyInAnyOrder(
            CameraField.ISO_MAXIMUM,
            CameraField.SLOWEST_SHUTTER,
            CameraField.FASTEST_SHUTTER,
            CameraField.FOCUS_MODES,
            CameraField.FOCUS_AREAS,
            CameraField.METERING_MODES,
            CameraField.RAW,
            CameraField.BRACKETING);

    var r = recommend(gear, null);
    assertThat(r.setting(Setting.APERTURE).evidence())
        .contains(EvidenceSource.EQUIPMENT_SPEC, EvidenceSource.GENERIC_PROFILE);
    assertThat(r.assumptions())
        .filteredOn(n -> n.code().equals("EQUIPMENT_VALUES_FILLED"))
        .singleElement()
        .satisfies(n -> assertThat(n.message()).contains("highest native ISO", "metering modes"));
  }

  @Test
  void aFilledCapabilityIsNamedButDoesNotMakeTheExposureGeneric() {
    Catalogue c =
        CatalogueFixtures.changed(f ->
            ((tools.jackson.databind.node.ObjectNode)
                    f.camera("example-full-frame-body").get("imageFormats"))
                .putNull("bracketing"));
    var camera = c.camera("example-full-frame-body", false).orElseThrow();
    var lens = c.lens("example-full-frame-zoom", false).orElseThrow();
    var gear = mapper.profile(c.pairing(camera, lens, false).orElseThrow());

    assertThat(gear.details().filledFromGeneric()).containsExactly(CameraField.BRACKETING);
    var r = recommend(gear, MeterReading.of(8, 1 / 125.0, 100));
    for (Setting s : new Setting[] {Setting.APERTURE, Setting.SHUTTER_SPEED, Setting.ISO}) {
      assertThat(r.setting(s).evidence())
          .as(s.name())
          .doesNotContain(EvidenceSource.GENERIC_PROFILE);
    }
    assertThat(r.assumptions())
        .filteredOn(n -> n.code().equals("EQUIPMENT_VALUES_FILLED"))
        .singleElement()
        .satisfies(n -> assertThat(n.message()).contains("exposure bracketing"));
  }

  @Test
  void anUnverifiedEntryIsNeverAManufacturerSpecification() {
    var gear = profile("example-full-frame-body", "example-unverified-prime");

    // The body is verified, but the pairing isn't: both are marked unverified.
    assertThat(gear.camera().source()).isEqualTo(SpecSource.MANUFACTURER_UNVERIFIED);
    assertThat(gear.lens().source()).isEqualTo(SpecSource.MANUFACTURER_UNVERIFIED);
    var r = recommend(gear, null);
    assertThat(r.settings())
        .allSatisfy(s -> assertThat(s.evidence()).doesNotContain(EvidenceSource.EQUIPMENT_SPEC));
    assertThat(r.setting(Setting.APERTURE).evidence())
        .contains(EvidenceSource.UNVERIFIED_EQUIPMENT_SPEC);
    assertThat(codes(r.assumptions())).contains("UNVERIFIED_EQUIPMENT");
  }

  @Test
  void cropModeUsesTheCroppedFormatAndSaysSo() {
    var gear = profile("example-full-frame-body", "example-aps-c-zoom");

    assertThat(gear.camera().sensorFormat()).isEqualTo(SensorFormat.APS_C_CANON);
    assertThat(gear.camera().effectiveCropFactor()).isEqualTo(1.6);
    assertThat(gear.details().cropMode()).isTrue();
    assertThat(codes(recommend(gear, null).assumptions())).contains("CROP_MODE");
  }

  @Test
  void aMinimumApertureThatChangesAlongTheZoomUsesTheOneAvailableEverywhere() {
    // The example APS-C zoom stops down to f/22 at 18 mm and f/32 at 45 mm.
    var gear = profile("example-aps-c-body", "example-aps-c-zoom");
    assertThat(gear.lens().minimumAperture()).isEqualTo(22);
  }

  @Test
  void aBodyWithOnlyAnElectronicShutterPlansWithItsElectronicRange() {
    // The Sony ZV-E10 II states only an electronic shutter, 1/8000 to 30 s.
    Catalogue real =
        PhotographyFixtures.loader()
            .catalogue(
                com.scenesense.photography.engine.PhotographyDataLoader.CATALOGUE_INDEX_RESOURCE);
    var camera = real.camera("sony-zv-e10-ii", true).orElseThrow();
    var lens = real.lens("sony-e-pz-16-50mm-f3-5-5-6-oss-ii", true).orElseThrow();
    var gear = mapper.profile(real.pairing(camera, lens, true).orElseThrow());
    assertThat(gear.camera().fastestShutterSeconds()).isEqualTo(1 / 8000.0);
    assertThat(gear.camera().slowestShutterSeconds()).isEqualTo(30);
    assertThat(gear.details().filledFromGeneric())
        .doesNotContain(CameraField.SLOWEST_SHUTTER, CameraField.FASTEST_SHUTTER);
    assertThat(gear.details().electronicFastestShutterSeconds()).isNull();
    assertThat(gear.details().electronicShutterOnly()).isTrue();
    assertThat(codes(recommend(gear, null).assumptions())).contains("ELECTRONIC_SHUTTER_ONLY");
  }

  @Test
  void aCompactUsesItsBuiltInLens() {
    var gear = profile("example-compact", "example-compact-lens");

    assertThat(gear.camera().lensMount()).isEqualTo(LensEntry.FIXED_MOUNT);
    assertThat(gear.lens().isZoom()).isFalse();
    assertThat(gear.camera().source()).isEqualTo(SpecSource.MANUFACTURER_VERIFIED);
  }

  @Test
  void theElectronicShutterIsMentionedOnlyWhenTheMechanicalOneFallsShort() {
    var full = profile("example-full-frame-body", "example-full-frame-zoom");
    assertThat(full.details().electronicFastestShutterSeconds()).isEqualTo(1 / 32000.0);

    // A bird in flight needs about 1/2000 s; a body that stops at 1/1000 s mechanically falls
    // short.
    var slowBody =
        new EquipmentProfile(
            PhotographyFixtures.camera(
                "MOCK slow body",
                SensorFormat.FULL_FRAME,
                100,
                51200,
                1 / 1000.0,
                Stabilisation.NONE),
            full.lens(),
            new EquipmentDetails(java.util.Set.of(), false, 1 / 8000.0, false));
    var bird =
        scene(SceneCategory.WILDLIFE, SubjectKind.BIRD)
            .motion(Motion.FAST, Confidence.HIGH)
            .light(LightSource.OVERCAST)
            .build();
    var meter = MeterReading.of(5.6, 1 / 500.0, 400);
    var r = engine.recommend(new RecommendationRequest(bird, slowBody, null, null, meter));
    assertThat(r.warnings())
        .filteredOn(n -> n.code().equals("ELECTRONIC_SHUTTER_AVAILABLE"))
        .singleElement()
        .satisfies(n -> assertThat(n.message()).contains("1/1000 s", "1/8000 s"));

    // The full-frame body's mechanical shutter is fast enough: no mention.
    var ok = engine.recommend(new RecommendationRequest(bird, full, null, null, meter));
    assertThat(codes(ok.warnings())).doesNotContain("ELECTRONIC_SHUTTER_AVAILABLE");
  }

  /**
   * Every pairing (example and real catalogue), every intent, with and without a meter reading:
   * values in limits.
   */
  @Test
  void everyPairingGivesSettingsWithinItsLimitsForEveryIntent() {
    var meters =
        new MeterReading[] {
          null,
          MeterReading.of(8, 1 / 125.0, 100),
          MeterReading.of(1.4, 1 / 15.0, 6400),
          MeterReading.of(16, 1 / 4000.0, 100)
        };
    int runs = 0;
    Catalogue real =
        PhotographyFixtures.loader()
            .catalogue(
                com.scenesense.photography.engine.PhotographyDataLoader.CATALOGUE_INDEX_RESOURCE);
    for (Catalogue cat : List.of(catalogue, real)) {
      for (CameraEntry camera : cat.cameras(true)) {
        for (LensEntry lens : cat.compatibleLenses(camera, true)) {
          var gear = mapper.profile(cat.pairing(camera, lens, true).orElseThrow());
          for (CreativeIntent intent : CreativeIntent.values()) {
            for (MeterReading meter : meters) {
              for (SubjectKind subject :
                  new SubjectKind[] {
                    SubjectKind.LANDSCAPE_FEATURE, SubjectKind.PERSON, SubjectKind.BIRD
                  }) {
                var r =
                    engine.recommend(
                        new RecommendationRequest(
                            scene(SceneCategory.OTHER, subject).build(),
                            gear,
                            intent,
                            null,
                            meter));
                if (meter == null) {
                  assertThat(r.setting(Setting.SHUTTER_SPEED).code()).isNull();
                }
                String iso = r.setting(Setting.ISO).code();
                if (iso != null && meter != null) {
                  assertThat(Double.parseDouble(iso))
                      .isBetween(
                          gear.camera().isoMinimum() * 0.89, gear.camera().isoMaximum() * 1.12);
                }
                runs++;
              }
            }
          }
        }
      }
    }
    assertThat(runs).isGreaterThan(500);
  }
}
