package com.scenesense.knowledge;

import com.scenesense.ai.EmbeddingProperties;
import com.scenesense.analysis.AiUsageRecord;
import com.scenesense.analysis.AiUsageRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Brings {@code knowledge_chunks} in line with the guides (PHASE-6-PLAN §3.2): adds and updates
 * changed passages, removes those of deleted sections, and embeds every passage without a current
 * embedding. Unchanged passages keep their embeddings, so a redeploy costs nothing. An embedding
 * failure leaves the remaining passages without vectors; search then falls back to keywords for
 * them, and the next start tries again.
 */
public class KnowledgeIngestor {

  private static final Logger log = LoggerFactory.getLogger(KnowledgeIngestor.class);

  public record Report(
      int added, int updated, int removed, int embedded, boolean embeddingFailed) {}

  private final KnowledgeLibrary library;
  private final KnowledgeChunkRepository repository;
  private final EmbeddingProvider embeddings;
  private final EmbeddingProperties embeddingProperties;
  private final AiUsageRepository usage;
  private final Chunker chunker;
  private final Clock clock;

  public KnowledgeIngestor(
      KnowledgeLibrary library,
      KnowledgeChunkRepository repository,
      EmbeddingProvider embeddings,
      EmbeddingProperties embeddingProperties,
      AiUsageRepository usage,
      Chunker chunker,
      Clock clock) {
    this.library = library;
    this.repository = repository;
    this.embeddings = embeddings;
    this.embeddingProperties = embeddingProperties;
    this.usage = usage;
    this.chunker = chunker;
    this.clock = clock;
  }

  public Report ingest() {
    Instant now = clock.instant();
    Map<String, KnowledgeChunk> stored = new HashMap<>();
    repository.findAll().forEach(c -> stored.put(c.id(), c));

    List<KnowledgeChunk> current = new ArrayList<>();
    int added = 0;
    int updated = 0;
    Set<String> ids = new HashSet<>();
    for (Guide guide : library.guides()) {
      for (KnowledgeChunk chunk : chunker.chunks(guide, now)) {
        ids.add(chunk.id());
        KnowledgeChunk old = stored.get(chunk.id());
        if (old != null && sameContent(old, chunk)) {
          current.add(old);
          continue;
        }
        if (old == null) {
          added++;
        } else {
          updated++;
        }
        // Keep the embedding when only metadata changed (tags, status, version).
        boolean sameText = old != null && old.contentHash().equals(chunk.contentHash());
        KnowledgeChunk next =
            sameText ? chunk.withEmbedding(old.embedding(), old.embeddingModel()) : chunk;
        current.add(repository.save(next));
      }
    }
    List<String> removed = stored.keySet().stream().filter(id -> !ids.contains(id)).toList();
    repository.deleteAllById(removed);

    int embedded = 0;
    boolean failed = false;
    if (embeddings.available()) {
      List<KnowledgeChunk> missing =
          current.stream().filter(c -> !embeddedWithCurrentModel(c)).toList();
      for (int from = 0; from < missing.size(); from += embeddingProperties.batchSize()) {
        List<KnowledgeChunk> batch =
            missing.subList(from, Math.min(missing.size(), from + embeddingProperties.batchSize()));
        try {
          embedded += embed(batch, current);
        } catch (EmbeddingProvider.EmbeddingException e) {
          log.error("Embedding knowledge passages failed; search uses keywords for them", e);
          recordFailure(e);
          failed = true;
          break;
        }
      }
    }
    Report report = new Report(added, updated, removed.size(), embedded, failed);
    log.info(
        "Knowledge base: {} passages ({} added, {} updated, {} removed, {} embedded)",
        current.size(),
        added,
        updated,
        removed.size(),
        embedded);
    return report;
  }

  private int embed(List<KnowledgeChunk> batch, List<KnowledgeChunk> current) {
    EmbeddingProvider.Result result =
        embeddings.embed(batch.stream().map(c -> c.heading() + "\n\n" + c.text()).toList());
    record(
        AiUsageRecord.Outcome.SUCCESS,
        result.provider(),
        result.model(),
        result.inputTokens(),
        result.estimatedCostUsd(),
        result.latency(),
        result.attempts());
    for (int i = 0; i < batch.size(); i++) {
      KnowledgeChunk next =
          repository.save(
              batch.get(i).withEmbedding(result.vectors().get(i), embeddingProperties.model()));
      current.replaceAll(c -> c.id().equals(next.id()) ? next : c);
    }
    return batch.size();
  }

  private boolean embeddedWithCurrentModel(KnowledgeChunk chunk) {
    return chunk.embedding() != null && embeddingProperties.model().equals(chunk.embeddingModel());
  }

  private static boolean sameContent(KnowledgeChunk a, KnowledgeChunk b) {
    return a.contentHash().equals(b.contentHash())
        && a.guideVersion() == b.guideVersion()
        && a.status() == b.status()
        && a.tags().equals(b.tags())
        && a.sourceId().equals(b.sourceId());
  }

  private void recordFailure(EmbeddingProvider.EmbeddingException e) {
    record(
        AiUsageRecord.Outcome.UNAVAILABLE,
        "openai",
        embeddingProperties.model(),
        0,
        null,
        Duration.ZERO,
        e.attempts());
  }

  private void record(
      AiUsageRecord.Outcome outcome,
      String provider,
      String model,
      long tokens,
      java.math.BigDecimal cost,
      Duration latency,
      int attempts) {
    try {
      usage.save(
          new AiUsageRecord(
              null,
              null,
              AiUsageRecord.Operation.EMBEDDING,
              outcome,
              provider,
              model,
              tokens,
              0,
              cost,
              latency.toMillis(),
              attempts,
              null,
              clock.instant()));
    } catch (RuntimeException e) {
      log.error("Could not record AI usage", e);
    }
  }
}
