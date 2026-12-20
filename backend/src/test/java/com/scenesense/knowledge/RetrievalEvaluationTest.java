package com.scenesense.knowledge;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.InputStream;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Recall@3 of the shipped guides on the evaluation questions (PHASE-6-PLAN §7). Runs keyword-only:
 * semantic recall needs real embeddings (0.98, 41 of 42, measured with the owner's key on
 * 2026-12-20; KNOWLEDGE-BASE-DESIGN). The floor stops a guide edit from quietly making search
 * worse; raise it as guides improve.
 */
class RetrievalEvaluationTest {

  /** Keyword-only recall@3 was 0.90 (38 of 42) on 2026-12-20; the floor leaves room for edits. */
  private static final double KEYWORD_RECALL_FLOOR = 0.85;

  @Test
  void keywordSearchFindsTheRightSectionsForMostQuestions() throws Exception {
    JsonMapper mapper = JsonMapper.builder().build();
    KnowledgeLibrary library = KnowledgeLibrary.load("knowledge/index.v1.json", mapper);
    Chunker chunker = new Chunker(1600);
    List<KnowledgeChunk> chunks = new ArrayList<>();
    library.guides().forEach(g -> chunks.addAll(chunker.chunks(g, Instant.EPOCH)));
    InMemoryKnowledgeRetriever retriever = new InMemoryKnowledgeRetriever(0.25);
    retriever.load(chunks);

    JsonNode questions;
    try (InputStream in =
        getClass().getClassLoader().getResourceAsStream("knowledge-eval/questions.v1.json")) {
      questions = mapper.readTree(in).path("questions");
    }
    Set<String> sections = new java.util.HashSet<>();
    chunks.forEach(c -> sections.add(c.guideSlug() + "#" + c.anchor()));

    int found = 0;
    List<String> missed = new ArrayList<>();
    for (JsonNode question : questions) {
      List<String> expected = new ArrayList<>();
      question.path("expected").forEach(e -> expected.add(e.asString()));
      assertThat(sections).as("expected sections exist").containsAll(expected);
      List<String> top =
          retriever
              .search(
                  new KnowledgeRetriever.Query(question.path("q").asString(), null, null, true, 3))
              .stream()
              .map(h -> h.chunk().guideSlug() + "#" + h.chunk().anchor())
              .toList();
      if (top.stream().anyMatch(expected::contains)) {
        found++;
      } else {
        missed.add(question.path("q").asString() + " -> " + top);
      }
    }
    double recall = (double) found / questions.size();
    System.out.printf(
        "Knowledge retrieval, keyword only: recall@3 %.2f (%d of %d)%n",
        recall, found, questions.size());
    missed.forEach(m -> System.out.println("  missed: " + m));
    assertThat(recall)
        .as("keyword recall@3; missed: %s", missed)
        .isGreaterThanOrEqualTo(KEYWORD_RECALL_FLOOR);
  }
}
