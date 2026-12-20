package com.scenesense.knowledge;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Gets the retriever ready: ingests (when enabled) and loads the stored passages. Tried at startup;
 * if MongoDB isn't reachable then, the application still starts (readiness reports the database)
 * and the next search tries again.
 */
public class KnowledgeIndex {

  private static final Logger log = LoggerFactory.getLogger(KnowledgeIndex.class);

  private final KnowledgeProperties properties;
  private final KnowledgeIngestor ingestor;
  private final KnowledgeChunkRepository repository;
  private final KnowledgeRetriever retriever;
  private volatile boolean ready;
  private volatile List<KnowledgeChunk> chunks = List.of();

  public KnowledgeIndex(
      KnowledgeProperties properties,
      KnowledgeIngestor ingestor,
      KnowledgeChunkRepository repository,
      KnowledgeRetriever retriever) {
    this.properties = properties;
    this.ingestor = ingestor;
    this.repository = repository;
    this.retriever = retriever;
  }

  /** Startup: failures are logged, not thrown. */
  public void prepareQuietly() {
    try {
      ensureReady();
    } catch (RuntimeException e) {
      log.error("Knowledge base not loaded at startup; the next search will try again", e);
    }
  }

  /** Before a search. Throws when MongoDB is still unreachable. */
  public void ensureReady() {
    if (ready) {
      return;
    }
    synchronized (this) {
      if (ready) {
        return;
      }
      if (properties.ingestOnStartup()) {
        ingestor.ingest();
      }
      load();
      ready = true;
    }
  }

  /** The passages the retriever holds, for tag-based choices. Call {@link #ensureReady} first. */
  public List<KnowledgeChunk> chunks() {
    return chunks;
  }

  private void load() {
    List<KnowledgeChunk> loaded = List.copyOf(repository.findAll());
    retriever.load(loaded);
    chunks = loaded;
  }

  /** For tests that ingest again with other data. */
  public synchronized void reload() {
    load();
    ready = true;
  }
}
