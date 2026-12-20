package com.scenesense.knowledge;

import static org.assertj.core.api.Assertions.assertThat;

import com.scenesense.knowledge.KnowledgeRetriever.Hit;
import com.scenesense.knowledge.KnowledgeRetriever.Match;
import com.scenesense.knowledge.KnowledgeRetriever.Query;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class InMemoryKnowledgeRetrieverTest {

  private final InMemoryKnowledgeRetriever retriever = new InMemoryKnowledgeRetriever(0.25);

  private static KnowledgeChunk chunk(
      String id, String topic, Guide.Status status, String heading, String text, double[] vector) {
    return new KnowledgeChunk(
        id,
        "own",
        id.split("#")[0],
        1,
        heading,
        id.split("#")[1],
        text,
        new KnowledgeChunk.Tags(List.of(topic), List.of(), List.of(), List.of(), List.of()),
        status,
        "hash-" + id,
        vector,
        vector == null ? null : "test-model",
        Instant.EPOCH);
  }

  @BeforeEach
  void load() {
    retriever.load(
        List.of(
            chunk(
                "aperture#depth#0",
                "APERTURE",
                Guide.Status.REVIEWED,
                "Depth of field",
                "A wide aperture gives a shallow depth of field and a soft background.",
                new double[] {1, 0, 0}),
            chunk(
                "shutter#motion#0",
                "SHUTTER_SPEED",
                Guide.Status.REVIEWED,
                "Freezing motion",
                "A fast shutter speed freezes moving subjects such as birds.",
                new double[] {0, 1, 0}),
            chunk(
                "night#noise#0",
                "NIGHT",
                Guide.Status.DRAFT,
                "Noise at night",
                "High ISO settings add noise in dark scenes.",
                new double[] {0, 0, 1}),
            chunk(
                "iso#basics#0",
                "ISO",
                Guide.Status.REVIEWED,
                "ISO basics",
                "ISO brightens the image after light reaches the sensor.",
                null)));
  }

  private List<String> ids(List<Hit> hits) {
    return hits.stream().map(h -> h.chunk().id()).toList();
  }

  @Test
  void findsPassagesByKeywordWithoutAVector() {
    var hits = retriever.search(new Query("background blur depth", null, null, true, 10));
    assertThat(ids(hits)).containsExactly("aperture#depth#0");
    assertThat(hits.getFirst().matchedBy()).containsExactly(Match.KEYWORD);
  }

  @Test
  void stemsPluralsAndIgnoresStopwords() {
    assertThat(ids(retriever.search(new Query("the bird", null, null, true, 10))))
        .containsExactly("shutter#motion#0");
    assertThat(retriever.search(new Query("what is the", null, null, true, 10))).isEmpty();
  }

  @Test
  void findsPassagesByMeaningWhenTheWordsDiffer() {
    var hits =
        retriever.search(new Query("stop action", new double[] {0.1, 0.9, 0}, null, true, 10));
    assertThat(ids(hits)).containsExactly("shutter#motion#0");
    assertThat(hits.getFirst().matchedBy()).containsExactly(Match.SEMANTIC);
  }

  @Test
  void ranksAPassageBothRankingsAgreeOnFirst() {
    var hits = retriever.search(new Query("noise iso", new double[] {0, 0.2, 1}, null, true, 10));
    // night#noise matches both ways; iso#basics only by keyword; shutter only weakly by meaning.
    assertThat(ids(hits).getFirst()).isEqualTo("night#noise#0");
    assertThat(hits.getFirst().matchedBy())
        .containsExactlyInAnyOrder(Match.SEMANTIC, Match.KEYWORD);
    assertThat(ids(hits)).contains("iso#basics#0");
  }

  @Test
  void leavesOutDraftsAndOtherTopicsWhenAsked() {
    assertThat(ids(retriever.search(new Query("noise", null, null, false, 10)))).isEmpty();
    assertThat(ids(retriever.search(new Query("noise", null, null, true, 10))))
        .containsExactly("night#noise#0");
    assertThat(
            ids(retriever.search(new Query("aperture shutter", null, "SHUTTER_SPEED", true, 10))))
        .containsExactly("shutter#motion#0");
  }

  @Test
  void skipsWeakMatchesAndVectorsOfAnotherSize() {
    assertThat(retriever.search(new Query("zzz", new double[] {-1, 0, 0}, null, true, 10)))
        .isEmpty();
    assertThat(retriever.search(new Query("zzz", new double[] {1, 0}, null, true, 10))).isEmpty();
  }

  @Test
  void respectsTheLimitAndReportsEmbeddings() {
    assertThat(retriever.search(new Query("a", new double[] {1, 1, 1}, null, true, 2))).hasSize(2);
    assertThat(retriever.hasEmbeddings()).isTrue();
    retriever.load(List.of());
    assertThat(retriever.hasEmbeddings()).isFalse();
    assertThat(retriever.search(new Query("aperture", null, null, true, 10))).isEmpty();
  }
}
