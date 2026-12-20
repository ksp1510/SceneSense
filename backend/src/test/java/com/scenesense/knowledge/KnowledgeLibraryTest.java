package com.scenesense.knowledge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.scenesense.knowledge.KnowledgeFiles.Licence;
import com.scenesense.knowledge.KnowledgeFiles.Source;
import com.scenesense.knowledge.KnowledgeFiles.SourceType;
import com.scenesense.knowledge.KnowledgeFiles.Topic;
import java.util.List;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class KnowledgeLibraryTest {

  private static final Topic TOPIC = new Topic("APERTURE", "Aperture", "Summary.");

  private static Source source(String id, Licence licence, boolean ingest) {
    return new Source(
        id,
        "Title " + id,
        null,
        SourceType.REFERENCE,
        null,
        null,
        null,
        licence,
        ingest,
        null,
        null,
        null);
  }

  private static Guide guide(String slug, String topic, List<String> sources, String... anchors) {
    List<Guide.Section> sections =
        java.util.Arrays.stream(anchors)
            .map(a ->
                new Guide.Section(
                    "Heading", a, Guide.Tags.NONE, List.of(Guide.Block.paragraph("Text."))))
            .toList();
    return new Guide(
        slug + ".md", slug, "Title", topic, "Summary", Guide.Status.DRAFT, 1, sources, sections);
  }

  @Test
  void loadsTheTestFixture() {
    KnowledgeLibrary library =
        KnowledgeLibrary.load("knowledge-fixture/index.v1.json", JsonMapper.builder().build());
    assertThat(library.topics())
        .extracting(Topic::id)
        .containsExactly("APERTURE", "SHUTTER_SPEED", "NIGHT");
    assertThat(library.guides())
        .extracting(Guide::slug)
        .containsExactly("aperture", "shutter-speed");
    assertThat(library.source("test-reference")).get().extracting(Source::ingest).isEqualTo(false);
  }

  @Test
  void refusesIngestionWithoutPermission() {
    assertThatThrownBy(() ->
            new KnowledgeLibrary(
                List.of(TOPIC), List.of(source("manual", Licence.LINK_ONLY, true)), List.of()))
        .hasMessageContaining("manual is marked for ingestion without permission");
    assertThatThrownBy(() ->
            new KnowledgeLibrary(
                List.of(TOPIC),
                List.of(source("pending", Licence.PERMISSION_PENDING, true)),
                List.of()))
        .hasMessageContaining("without permission");
  }

  @Test
  void refusesAGuideWhoseOwnSourceMayNotBeIngested() {
    var sources =
        List.of(source("own", Licence.OWNED, true), source("link", Licence.LINK_ONLY, false));
    assertThatThrownBy(() ->
            new KnowledgeLibrary(
                List.of(TOPIC),
                sources,
                List.of(guide("g", "APERTURE", List.of("link", "own"), "a"))))
        .hasMessageContaining("its first source, link, isn't one SceneSense may ingest");
  }

  @Test
  void refusesUnknownTopicsSourcesAndDuplicates() {
    var sources = List.of(source("own", Licence.OWNED, true));
    assertThatThrownBy(() ->
            new KnowledgeLibrary(
                List.of(TOPIC), sources, List.of(guide("g", "ISO", List.of("own"), "a"))))
        .hasMessageContaining("unknown topic ISO");
    assertThatThrownBy(() ->
            new KnowledgeLibrary(
                List.of(TOPIC), sources, List.of(guide("g", "APERTURE", List.of("own", "x"), "a"))))
        .hasMessageContaining("unknown source x");
    assertThatThrownBy(() ->
            new KnowledgeLibrary(
                List.of(TOPIC),
                sources,
                List.of(
                    guide("g", "APERTURE", List.of("own"), "a"),
                    guide("g", "APERTURE", List.of("own"), "b"))))
        .hasMessageContaining("duplicate guide slug g");
    assertThatThrownBy(() ->
            new KnowledgeLibrary(
                List.of(TOPIC), sources, List.of(guide("g", "APERTURE", List.of("own"), "a", "a"))))
        .hasMessageContaining("duplicate anchor a");
    assertThatThrownBy(() ->
            new KnowledgeLibrary(
                List.of(TOPIC),
                List.of(source("own", Licence.OWNED, true), source("own", Licence.OWNED, true)),
                List.of()))
        .hasMessageContaining("duplicate source own");
  }
}
