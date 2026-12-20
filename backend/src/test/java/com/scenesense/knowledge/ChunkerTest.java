package com.scenesense.knowledge;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class ChunkerTest {

  private static final Instant NOW = Instant.parse("2026-12-20T10:00:00Z");

  private static Guide guide(List<Guide.Block> blocks) {
    return new Guide(
        "g.md",
        "guide",
        "Guide",
        "APERTURE",
        "Summary",
        Guide.Status.REVIEWED,
        2,
        List.of("own", "other"),
        List.of(
            new Guide.Section(
                "Section",
                "section",
                new Guide.Tags(List.of("APERTURE"), List.of("BOKEH"), List.of(), List.of()),
                blocks)));
  }

  @Test
  void keepsAShortSectionWhole() {
    var chunks =
        new Chunker(200)
            .chunks(
                guide(List.of(Guide.Block.paragraph("One."), Guide.Block.list(List.of("a", "b")))),
                NOW);
    assertThat(chunks).hasSize(1);
    KnowledgeChunk chunk = chunks.getFirst();
    assertThat(chunk.id()).isEqualTo("guide#section#0");
    assertThat(chunk.text()).isEqualTo("One.\n\n- a\n- b");
    assertThat(chunk.sourceId()).isEqualTo("own");
    assertThat(chunk.guideVersion()).isEqualTo(2);
    assertThat(chunk.tags().topics()).containsExactly("APERTURE");
    assertThat(chunk.tags().intents()).containsExactly("BOKEH");
    assertThat(chunk.contentHash()).hasSize(64);
    assertThat(chunk.embedding()).isNull();
  }

  @Test
  void splitsALongSectionBetweenBlocksOnly() {
    String a = "a".repeat(120);
    String b = "b".repeat(120);
    String c = "c".repeat(300);
    var chunks =
        new Chunker(200)
            .chunks(
                guide(
                    List.of(
                        Guide.Block.paragraph(a),
                        Guide.Block.paragraph(b),
                        Guide.Block.paragraph(c))),
                NOW);
    assertThat(chunks)
        .extracting(KnowledgeChunk::id)
        .containsExactly("guide#section#0", "guide#section#1", "guide#section#2");
    // A block longer than the limit stays whole rather than being cut mid-sentence.
    assertThat(chunks).extracting(KnowledgeChunk::text).containsExactly(a, b, c);
  }

  @Test
  void hashesAreStableAndChangeWithTheText() {
    var one = new Chunker(200).chunks(guide(List.of(Guide.Block.paragraph("Same."))), NOW);
    var two =
        new Chunker(200)
            .chunks(guide(List.of(Guide.Block.paragraph("Same."))), NOW.plusSeconds(60));
    var three = new Chunker(200).chunks(guide(List.of(Guide.Block.paragraph("Changed."))), NOW);
    assertThat(one.getFirst().contentHash()).isEqualTo(two.getFirst().contentHash());
    assertThat(one.getFirst().contentHash()).isNotEqualTo(three.getFirst().contentHash());
  }
}
