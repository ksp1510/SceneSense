package com.scenesense.photography.catalogue;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.scenesense.photography.catalogue.ManufacturerNames.NamedSetting;
import java.util.Optional;
import java.util.function.Consumer;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.node.ObjectNode;

/** Manufacturer names for neutral terms (PHASE-4-PLAN §15), on the example catalogue. */
class ManufacturerNamesTest {

  private final Catalogue catalogue = CatalogueFixtures.catalogue();

  private Optional<String> name(String camera, NamedSetting setting, String term) {
    return catalogue.localName(camera, setting, term, false).map(Catalogue.LocalName::name);
  }

  @Nested
  class Lookup {

    @Test
    void givesTheManufacturersNameWithItsSource() {
      var av =
          catalogue
              .localName(
                  "example-full-frame-body", NamedSetting.SHOOTING_MODE, "APERTURE_PRIORITY", false)
              .orElseThrow();
      assertThat(av.name()).isEqualTo("Av");
      assertThat(av.verified()).isTrue();
      assertThat(av.source().url()).isEqualTo("https://example.com/manual");
      assertThat(name("example-full-frame-body", NamedSetting.METERING, "EVALUATIVE"))
          .contains("Evaluative");
      assertThat(name("example-full-frame-body", NamedSetting.FOCUS_MODE, "CONTINUOUS"))
          .contains("Servo AF");
    }

    @Test
    void aBodysOwnNameWinsWithItsOwnSource() {
      var servo =
          catalogue
              .localName("example-aps-c-body", NamedSetting.FOCUS_MODE, "CONTINUOUS", false)
              .orElseThrow();
      assertThat(servo.name()).isEqualTo("AI Servo AF");
      assertThat(servo.source().url()).isEqualTo("https://example.com/older-manual");
      assertThat(name("example-aps-c-body", NamedSetting.FOCUS_MODE, "SINGLE"))
          .contains("One-Shot AF");
    }

    @Test
    void noNameForATermTheManufacturerFileLeavesOut() {
      assertThat(name("example-full-frame-body", NamedSetting.METERING, "CENTRE_WEIGHTED"))
          .isEmpty();
      assertThat(name("example-full-frame-body", NamedSetting.FOCUS_MODE, "MANUAL")).isEmpty();
    }

    @Test
    void noNameWhereTheBodysEntryDoesntStateTheMode() {
      // The sparse body states its exposure modes but not its focus or metering modes.
      assertThat(name("example-sparse-body", NamedSetting.SHOOTING_MODE, "MANUAL")).contains("M");
      assertThat(name("example-sparse-body", NamedSetting.FOCUS_MODE, "SINGLE")).isEmpty();
      assertThat(name("example-sparse-body", NamedSetting.METERING, "EVALUATIVE")).isEmpty();
    }

    @Test
    void noNameForAnUnknownOrHiddenBodyOrAnUnknownTerm() {
      assertThat(name("no-such-body", NamedSetting.SHOOTING_MODE, "MANUAL")).isEmpty();
      assertThat(name(null, NamedSetting.SHOOTING_MODE, "MANUAL")).isEmpty();
      assertThat(name("example-unverified-body", NamedSetting.SHOOTING_MODE, "MANUAL")).isEmpty();
      assertThat(
              catalogue.localName(
                  "example-unverified-body", NamedSetting.SHOOTING_MODE, "MANUAL", true))
          .map(Catalogue.LocalName::name)
          .contains("M");
      assertThat(name("example-full-frame-body", NamedSetting.SHOOTING_MODE, "5.6")).isEmpty();
      assertThat(name("example-full-frame-body", null, "MANUAL")).isEmpty();
    }

    @Test
    void unverifiedNamesAreHiddenUnlessUnverifiedEntriesAreShown() {
      Catalogue unverified =
          CatalogueFixtures.withNames(f -> {
            ObjectNode v = (ObjectNode) first(f).get("verification");
            v.put("status", "UNVERIFIED").putNull("verifiedBy").putNull("verifiedOn");
          });
      assertThat(
              unverified.localName(
                  "example-full-frame-body", NamedSetting.SHOOTING_MODE, "MANUAL", false))
          .isEmpty();
      var shown =
          unverified
              .localName("example-full-frame-body", NamedSetting.SHOOTING_MODE, "MANUAL", true)
              .orElseThrow();
      assertThat(shown.name()).isEqualTo("M");
      assertThat(shown.verified()).isFalse();
    }
  }

  @Nested
  class Validation {

    private void refused(Consumer<ObjectNode> change, String message) {
      assertThatThrownBy(() -> CatalogueFixtures.withNames(change))
          .hasStackTraceContaining(message);
    }

    @Test
    void namesAreShortAndNotBlank() {
      refused(f -> exposure(f).put("name", " "), "a name can't be blank");
      refused(f -> exposure(f).put("name", "x".repeat(41)), "at most 40 characters");
    }

    @Test
    void everyNameCitesAListedSourceAndEverySourceIsCited() {
      refused(f -> exposure(f).put("source", "missing"), "cites a source that isn't listed");
      refused(
          f ->
              ((ObjectNode) first(f).get("sources"))
                  .set("unused", first(f).get("sources").get("manual")),
          "source unused isn't cited");
    }

    @Test
    void onlyKnownTermsAndManufacturers() {
      refused(
          f -> ((ObjectNode) first(f).get("names").get("metering")).set("MATRIX", exposure(f)),
          "MATRIX");
      refused(f -> body(f).put("term", "AI_SERVO"), "unknown FOCUS_MODE term AI_SERVO");
      refused(f -> f.withArray("manufacturers").add(first(f).deepCopy()), "listed twice");
    }

    @Test
    void aBodyNameIsForOneOfTheManufacturersBodiesThatHasTheMode() {
      refused(
          f -> body(f).withArray("cameras").add("no-such-body"),
          "body name for unknown camera no-such-body");
      refused(
          f -> body(f).withArray("cameras").add("example-sparse-body"),
          "example-sparse-body doesn't support CONTINUOUS");
      refused(
          f -> first(f).withArray("bodies").add(body(f).deepCopy()),
          "two body names for example-aps-c-body");
    }

    @Test
    void theRealCatalogueLoadsWithItsNames() {
      // Fails startup if the shipped names file is invalid.
      com.scenesense.photography.PhotographyFixtures.loader()
          .catalogue(
              com.scenesense.photography.engine.PhotographyDataLoader.CATALOGUE_INDEX_RESOURCE);
    }
  }

  private static ObjectNode first(ObjectNode file) {
    return (ObjectNode) file.get("manufacturers").get(0);
  }

  private static ObjectNode exposure(ObjectNode file) {
    return (ObjectNode) first(file).get("names").get("exposureMode").get("MANUAL");
  }

  private static ObjectNode body(ObjectNode file) {
    return (ObjectNode) first(file).get("bodies").get(0);
  }
}
