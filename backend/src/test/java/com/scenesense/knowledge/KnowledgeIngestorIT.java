package com.scenesense.knowledge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.scenesense.ai.EmbeddingProperties;
import com.scenesense.analysis.AiUsageRecord;
import com.scenesense.analysis.AiUsageRepository;
import com.scenesense.knowledge.KnowledgeFiles.Licence;
import com.scenesense.knowledge.KnowledgeFiles.Source;
import com.scenesense.knowledge.KnowledgeFiles.SourceType;
import com.scenesense.support.IntegrationTest;
import java.time.Clock;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Ingestion against a real MongoDB with hand-built guides (mock data) and a mock provider. */
class KnowledgeIngestorIT extends IntegrationTest {

  @Autowired KnowledgeChunkRepository chunks;
  @Autowired AiUsageRepository usage;

  private final EmbeddingProvider provider = mock(EmbeddingProvider.class);

  private static Guide guide(Guide.Status status, List<String> settings, String... texts) {
    List<Guide.Section> sections =
        java.util.stream.IntStream.range(0, texts.length)
            .mapToObj(i ->
                new Guide.Section(
                    "Section " + i,
                    "s" + i,
                    new Guide.Tags(settings, List.of(), List.of(), List.of()),
                    List.of(Guide.Block.paragraph(texts[i]))))
            .toList();
    return new Guide(
        "g.md", "g", "Guide", "APERTURE", "Summary", status, 1, List.of("own"), sections);
  }

  private KnowledgeIngestor ingestor(Guide guide, String model, int batchSize) {
    var library =
        new KnowledgeLibrary(
            List.of(new KnowledgeFiles.Topic("APERTURE", "Aperture", "Summary")),
            List.of(
                new Source(
                    "own",
                    "Own",
                    null,
                    SourceType.SCENESENSE_GUIDE,
                    null,
                    null,
                    null,
                    Licence.OWNED,
                    true,
                    null,
                    null,
                    null)),
            List.of(guide));
    return new KnowledgeIngestor(
        library,
        chunks,
        provider,
        new EmbeddingProperties(model, null, batchSize, Duration.ofSeconds(1)),
        usage,
        new Chunker(1600),
        Clock.systemUTC());
  }

  private void embedsAnything() {
    when(provider.available()).thenReturn(true);
    when(provider.embed(anyList()))
        .thenAnswer(i -> {
          List<String> texts = i.getArgument(0);
          return new EmbeddingProvider.Result(
              texts.stream().map(t -> new double[] {t.length(), 1}).toList(),
              "test",
              "m",
              5,
              null,
              Duration.ZERO,
              1);
        });
  }

  private Map<String, KnowledgeChunk> stored() {
    return chunks.findAll().stream().collect(Collectors.toMap(KnowledgeChunk::id, c -> c));
  }

  @Test
  void embedsOnceAndKeepsUnchangedPassages() {
    embedsAnything();
    var first = ingestor(guide(Guide.Status.DRAFT, List.of(), "One.", "Two."), "m1", 100).ingest();
    assertThat(first).isEqualTo(new KnowledgeIngestor.Report(2, 0, 0, 2, false));
    assertThat(usage.findAll())
        .singleElement()
        .satisfies(u -> {
          assertThat(u.operation()).isEqualTo(AiUsageRecord.Operation.EMBEDDING);
          assertThat(u.userId()).isNull();
        });

    var again = ingestor(guide(Guide.Status.DRAFT, List.of(), "One.", "Two."), "m1", 100).ingest();
    assertThat(again).isEqualTo(new KnowledgeIngestor.Report(0, 0, 0, 0, false));
    verify(provider, times(1)).embed(anyList());
  }

  @Test
  void reEmbedsChangedTextButNotChangedTags() {
    embedsAnything();
    ingestor(guide(Guide.Status.DRAFT, List.of(), "One.", "Two."), "m1", 100).ingest();
    double[] before = stored().get("g#s0#0").embedding();

    var tagged =
        ingestor(
                guide(Guide.Status.REVIEWED, List.of("APERTURE"), "One.", "Two changed."),
                "m1",
                100)
            .ingest();
    assertThat(tagged).isEqualTo(new KnowledgeIngestor.Report(0, 2, 0, 1, false));
    var now = stored();
    assertThat(now.get("g#s0#0").embedding()).isEqualTo(before);
    assertThat(now.get("g#s0#0").status()).isEqualTo(Guide.Status.REVIEWED);
    assertThat(now.get("g#s0#0").tags().settings()).containsExactly("APERTURE");
    assertThat(now.get("g#s1#0").text()).isEqualTo("Two changed.");
    assertThat(now.get("g#s1#0").embedding()).isNotNull();
  }

  @Test
  void removesDeletedSectionsAndReEmbedsForANewModel() {
    embedsAnything();
    ingestor(guide(Guide.Status.DRAFT, List.of(), "One.", "Two."), "m1", 100).ingest();
    var report = ingestor(guide(Guide.Status.DRAFT, List.of(), "One."), "m2", 100).ingest();
    assertThat(report).isEqualTo(new KnowledgeIngestor.Report(0, 0, 1, 1, false));
    assertThat(stored()).containsOnlyKeys("g#s0#0");
    assertThat(stored().get("g#s0#0").embeddingModel()).isEqualTo("m2");
  }

  @Test
  void aFailedBatchLeavesTheRestForNextTime() {
    when(provider.available()).thenReturn(true);
    when(provider.embed(anyList()))
        .thenAnswer(i ->
            new EmbeddingProvider.Result(
                List.of(new double[] {1, 0}), "test", "m", 5, null, Duration.ZERO, 1))
        .thenThrow(new EmbeddingProvider.EmbeddingException("down", 3, null));
    var report = ingestor(guide(Guide.Status.DRAFT, List.of(), "A.", "B.", "C."), "m1", 1).ingest();
    assertThat(report).isEqualTo(new KnowledgeIngestor.Report(3, 0, 0, 1, true));
    assertThat(stored().values()).filteredOn(c -> c.embedding() != null).hasSize(1);
    assertThat(usage.findAll())
        .extracting(AiUsageRecord::outcome)
        .containsExactlyInAnyOrder(
            AiUsageRecord.Outcome.SUCCESS, AiUsageRecord.Outcome.UNAVAILABLE);

    org.mockito.Mockito.reset(provider);
    embedsAnything();
    var retry = ingestor(guide(Guide.Status.DRAFT, List.of(), "A.", "B.", "C."), "m1", 1).ingest();
    assertThat(retry.embedded()).isEqualTo(2);
    assertThat(stored().values()).allSatisfy(c -> assertThat(c.embedding()).isNotNull());
  }

  @Test
  void storesPassagesWithoutVectorsWhenEmbeddingsAreOff() {
    when(provider.available()).thenReturn(false);
    var report = ingestor(guide(Guide.Status.DRAFT, List.of(), "One."), "m1", 100).ingest();
    assertThat(report).isEqualTo(new KnowledgeIngestor.Report(1, 0, 0, 0, false));
    verify(provider, never()).embed(anyList());
    assertThat(Arrays.asList(stored().get("g#s0#0").embedding() == null)).containsExactly(true);
  }
}
