package com.scenesense.knowledge;

import java.util.List;
import java.util.Set;

/**
 * Finds passages for a query (PHASE-6-PLAN K7). Implementations: in memory now; Atlas Vector Search
 * in step 6d. Callers never see which one answered.
 */
public interface KnowledgeRetriever {

  /** Replaces what is searched. Called after each ingestion. */
  void load(List<KnowledgeChunk> chunks);

  /** True when at least one passage has an embedding, so a query vector is worth computing. */
  boolean hasEmbeddings();

  List<Hit> search(Query query);

  /**
   * @param text the user's words
   * @param vector the query's embedding, or null for keyword matching only
   * @param topic only passages of this topic, or null
   * @param includeDrafts whether guides not yet reviewed may be returned (K3)
   */
  record Query(String text, double[] vector, String topic, boolean includeDrafts, int limit) {}

  enum Match {
    SEMANTIC,
    KEYWORD
  }

  record Hit(KnowledgeChunk chunk, double score, Set<Match> matchedBy) {}
}
