package com.scenesense.knowledge;

import static org.assertj.core.api.Assertions.assertThat;

import com.scenesense.knowledge.KnowledgeFiles.Source;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/** The shipped knowledge files load and keep to the source rules (PHASE-6-PLAN K1, K4). */
class KnowledgeDataTest {

  private final KnowledgeLibrary library =
      KnowledgeLibrary.load("knowledge/index.v1.json", JsonMapper.builder().build());

  @Test
  void offersThePrdTopics() {
    assertThat(library.topics())
        .extracting(KnowledgeFiles.Topic::id)
        .containsExactly(
            "EXPOSURE_TRIANGLE",
            "APERTURE",
            "SHUTTER_SPEED",
            "ISO",
            "FOCUS",
            "METERING",
            "WHITE_BALANCE",
            "COMPOSITION",
            "LIGHTING",
            "LANDSCAPE",
            "PORTRAIT",
            "WILDLIFE",
            "NIGHT",
            "MACRO",
            "WORKFLOWS");
  }

  @Test
  void ingestsOnlyWhatSceneSenseMayStore() {
    for (Source source : library.sources()) {
      if (source.ingest()) {
        assertThat(source.licence().allowsIngestion()).as(source.id()).isTrue();
      }
    }
    // The Handbook has permission but its file hasn't been supplied and read (PHASE-6-PLAN §10).
    assertThat(library.source("digital-photography-camera-master-handbook"))
        .get()
        .extracting(Source::ingest)
        .isEqualTo(false);
  }

  @Test
  void everyTopicHasAGuideAndEveryGuideCitesAReference() {
    for (KnowledgeFiles.Topic topic : library.topics()) {
      assertThat(library.guides()).as(topic.id()).anyMatch(g -> g.topic().equals(topic.id()));
    }
    for (Guide guide : library.guides()) {
      assertThat(guide.sources()).as(guide.slug()).hasSizeGreaterThan(1);
      for (String id : guide.sources().subList(1, guide.sources().size())) {
        Source source = library.source(id).orElseThrow();
        assertThat(source.url()).as(id).startsWith("https://");
        assertThat(source.ingest()).as(id + " is cited, not stored").isFalse();
      }
    }
  }

  @Test
  void everyGuideCitesItsOwnSourceFirst() {
    for (Guide guide : library.guides()) {
      assertThat(library.source(guide.sources().getFirst()).orElseThrow().ingest())
          .as(guide.slug())
          .isTrue();
    }
  }
}
