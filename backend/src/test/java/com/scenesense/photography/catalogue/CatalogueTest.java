package com.scenesense.photography.catalogue;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.scenesense.photography.PhotographyFixtures;
import com.scenesense.photography.equipment.SensorFormat;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.node.JsonNodeFactory;

/** The catalogue's lookups, compatibility and startup validation (PHASE-4-PLAN §3.4, §4). */
class CatalogueTest {

  private final Catalogue catalogue = CatalogueFixtures.catalogue();

  private CameraEntry camera(String id) {
    return catalogue.camera(id, true).orElseThrow();
  }

  private LensEntry lens(String id) {
    return catalogue.lens(id, true).orElseThrow();
  }

  @Nested
  class Visibility {

    @Test
    void offersOnlyVerifiedEntriesUnlessSwitchedOn() {
      assertThat(catalogue.cameras(false))
          .extracting(CameraEntry::id)
          .doesNotContain("example-unverified-body")
          .contains("example-full-frame-body", "example-compact");
      assertThat(catalogue.cameras(true))
          .extracting(CameraEntry::id)
          .contains("example-unverified-body");
      assertThat(catalogue.camera("example-unverified-body", false)).isEmpty();
      assertThat(catalogue.lens("example-unverified-prime", false)).isEmpty();
    }

    @Test
    void listsBuiltInLensesOnlyWithTheirCamera() {
      assertThat(catalogue.lenses(true))
          .extracting(LensEntry::id)
          .doesNotContain("example-compact-lens");
      assertThat(catalogue.compatibleLenses(camera("example-compact"), false))
          .extracting(LensEntry::id)
          .containsExactly("example-compact-lens");
    }

    @Test
    void aRetiredEntryResolvesButIsNotOffered() {
      Catalogue retired =
          CatalogueFixtures.changed(f ->
              ((tools.jackson.databind.node.ObjectNode)
                      f.camera("example-aps-c-body").get("verification"))
                  .put("retired", true));
      assertThat(retired.cameras(false))
          .extracting(CameraEntry::id)
          .doesNotContain("example-aps-c-body");
      assertThat(retired.camera("example-aps-c-body", false)).isPresent();
    }

    @Test
    void anUnverifiedMountHidesItsBodiesAndLenses() {
      Catalogue c =
          CatalogueFixtures.changed(f -> {
            var v = JsonNodeFactory.instance.objectNode();
            v.put("status", "UNVERIFIED");
            v.putNull("verifiedBy");
            v.putNull("verifiedOn");
            v.put("retired", false);
            v.putNull("notes");
            f.mount().set("verification", v);
          });
      assertThat(c.cameras(false)).extracting(CameraEntry::id).containsExactly("example-compact");
      assertThat(c.lenses(false)).isEmpty();
    }
  }

  @Nested
  class Compatibility {

    @Test
    void aFullFrameLensFitsAnApsCBodyWithoutCropMode() {
      var p =
          catalogue.pairing(camera("example-aps-c-body"), lens("example-full-frame-zoom"), false);
      assertThat(p).isPresent();
      assertThat(p.get().cropMode()).isFalse();
      assertThat(p.get().format()).isEqualTo(SensorFormat.APS_C_CANON);
    }

    @Test
    void anApsCLensOnAFullFrameBodyUsesItsDocumentedCropMode() {
      var p =
          catalogue.pairing(camera("example-full-frame-body"), lens("example-aps-c-zoom"), false);
      assertThat(p).isPresent();
      assertThat(p.get().cropMode()).isTrue();
      assertThat(p.get().format()).isEqualTo(SensorFormat.APS_C_CANON);
      assertThat(p.get().cropFactor()).isEqualTo(1.6);
    }

    @Test
    void anApsCLensIsNotOfferedOnAFullFrameBodyWithoutDocumentedCropMode() {
      assertThat(
              catalogue.pairing(camera("example-sparse-body"), lens("example-aps-c-zoom"), false))
          .isEmpty();
      assertThat(catalogue.compatibleLenses(camera("example-sparse-body"), false))
          .extracting(LensEntry::id)
          .containsExactly("example-full-frame-zoom");
    }

    @Test
    void aCompactTakesOnlyItsBuiltInLensAndABodyNever() {
      assertThat(
              catalogue.pairing(camera("example-compact"), lens("example-full-frame-zoom"), false))
          .isEmpty();
      assertThat(
              catalogue.pairing(camera("example-aps-c-body"), lens("example-compact-lens"), false))
          .isEmpty();
    }

    @Test
    void anUnverifiedLensPairsOnlyWhereSwitchedOn() {
      var body = camera("example-full-frame-body");
      var prime = lens("example-unverified-prime");
      assertThat(catalogue.pairing(body, prime, false)).isEmpty();
      var p = catalogue.pairing(body, prime, true);
      assertThat(p).isPresent();
      assertThat(p.get().verified()).isFalse();
    }
  }

  /** The real catalogue's data (PHASE-4-PLAN §7). */
  @Nested
  class RealCatalogue {

    private final Catalogue real =
        PhotographyFixtures.loader()
            .catalogue(
                com.scenesense.photography.engine.PhotographyDataLoader.CATALOGUE_INDEX_RESOURCE);

    private java.util.stream.Stream<java.util.Map<String, SourceRef>> allSources() {
      return java.util.stream.Stream.concat(
          real.cameras(true).stream().map(CameraEntry::sources),
          java.util.stream.Stream.concat(
              real.lenses(true).stream().map(LensEntry::sources),
              real.cameras(true).stream()
                  .flatMap(c -> real.compatibleLenses(c, true).stream())
                  .map(LensEntry::sources)));
    }

    @Test
    void containsNoTestData() {
      assertThat(allSources().flatMap(s -> s.values().stream()))
          .isNotEmpty()
          .allSatisfy(s -> assertThat(s.url()).doesNotContain("example.com"));
    }

    @Test
    void offersOnlyVerifiedEntriesInProduction() {
      assertThat(real.cameras(false))
          .allSatisfy(c -> assertThat(c.verification().verified()).isTrue());
      assertThat(real.lenses(false))
          .allSatisfy(l -> assertThat(l.verification().verified()).isTrue());
    }

    @Test
    void everyUnverifiedEntrySaysWhatToCheck() {
      assertThat(real.cameras(true))
          .filteredOn(c -> !c.verification().verified())
          .allSatisfy(c -> assertThat(c.verification().notes()).isNotBlank());
      assertThat(real.lenses(true))
          .filteredOn(l -> !l.verification().verified())
          .allSatisfy(l -> assertThat(l.verification().notes()).isNotBlank());
    }

    @Test
    void everyBodyHasAtLeastOneLens() {
      assertThat(real.cameras(true))
          .allSatisfy(c -> assertThat(real.compatibleLenses(c, true)).as(c.id()).isNotEmpty());
    }
  }

  @Nested
  class Validation {

    @Test
    void theRealCatalogueAndTheFixtureLoad() {
      var loader = PhotographyFixtures.loader();
      loader.catalogue(
          com.scenesense.photography.engine.PhotographyDataLoader.CATALOGUE_INDEX_RESOURCE);
      assertThat(catalogue.cameras(true)).hasSize(5);
    }

    @Test
    void rejectsACitationOfAnUnlistedSource() {
      assertRejected(
          f ->
              ((tools.jackson.databind.node.ObjectNode) f.camera("example-aps-c-body").get("iso"))
                  .put("source", "nowhere"),
          "cites a source that isn't listed");
    }

    @Test
    void rejectsASourceNobodyCites() {
      assertRejected(
          f ->
              ((tools.jackson.databind.node.ObjectNode)
                      f.camera("example-aps-c-body").get("sources"))
                  .set("extra", f.camera("example-aps-c-body").get("sources").get("spec")),
          "isn't cited");
    }

    @Test
    void rejectsASourceWithoutHttps() {
      assertRejected(
          f ->
              ((tools.jackson.databind.node.ObjectNode)
                      f.lens("example-aps-c-zoom").get("sources").get("spec"))
                  .put("url", "http://example.com/x"),
          "https URL");
    }

    @Test
    void rejectsAVerifiedEntryWithoutWhoAndWhen() {
      assertRejected(
          f ->
              ((tools.jackson.databind.node.ObjectNode)
                      f.camera("example-aps-c-body").get("verification"))
                  .putNull("verifiedBy"),
          "verifiedBy and verifiedOn");
    }

    @Test
    void rejectsAnUnknownMountAndAnUnacceptedCoverage() {
      assertRejected(
          f ->
              ((tools.jackson.databind.node.ObjectNode) f.camera("example-aps-c-body").get("mount"))
                  .put("lensMount", "NO_SUCH_MOUNT"),
          "unknown mount");
      assertRejected(
          f -> f.lens("example-aps-c-zoom").put("coverage", "FOUR_THIRDS"),
          "doesn't accept coverage");
    }

    @Test
    void rejectsDuplicateIds() {
      assertRejected(
          f -> f.camera("example-sparse-body").put("id", "example-aps-c-body"), "duplicate camera");
    }

    @Test
    void rejectsABuiltInLensProblem() {
      assertRejected(
          f -> f.lens("example-compact-lens").put("lensMount", "EXAMPLE_MOUNT"),
          "must have mount FIXED");
      assertRejected(f -> f.camera("example-compact").put("type", "MIRRORLESS"), "built-in lens");
    }

    @Test
    void rejectsCropModeForACoverageThatAlreadyFits() {
      assertRejected(
          f -> {
            var crop = JsonNodeFactory.instance.objectNode();
            crop.put("coverage", "FULL_FRAME");
            crop.put("cropFactor", 1.0);
            ((tools.jackson.databind.node.ArrayNode)
                    f.camera("example-aps-c-body").get("mount").get("autoCrop"))
                .add(crop);
          },
          "mode for a");
    }

    @Test
    void rejectsAMissingFieldAndAnUnknownOne() {
      assertThatThrownBy(
              () -> CatalogueFixtures.changed(f -> f.camera("example-aps-c-body").remove("iso")))
          .hasMessageContaining("iso");
      assertThatThrownBy(() ->
              CatalogueFixtures.changed(f -> f.camera("example-aps-c-body").put("colour", "red")))
          .hasMessageContaining("colour");
    }

    private void assertRejected(
        java.util.function.Consumer<CatalogueFixtures.Files> change, String message) {
      assertThatThrownBy(() -> CatalogueFixtures.changed(change)).hasMessageContaining(message);
    }
  }
}
