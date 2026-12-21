package com.scenesense.knowledge;

import com.mongodb.MongoException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.bson.Document;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.mongodb.core.MongoTemplate;

/**
 * Atlas Vector Search ({@code $vectorSearch}) plus Atlas Search ({@code $search}), fused by
 * reciprocal rank like the in-memory retriever (PHASE-6-PLAN K7, step 6d). Selected with {@code
 * KNOWLEDGE_RETRIEVER=atlas}.
 *
 * <p>If Atlas can't run a search (an index still building or missing, or a database that isn't
 * Atlas), the search is answered by the in-memory retriever over the loaded passages, and a warning
 * is logged, so the Learning Centre keeps working.
 */
public class AtlasKnowledgeRetriever implements KnowledgeRetriever {

  private static final Logger log = LoggerFactory.getLogger(AtlasKnowledgeRetriever.class);

  /** As in {@link InMemoryKnowledgeRetriever}: rank constant and candidates per ranking. */
  static final int RRF_K = 60;

  static final int CANDIDATES = 50;

  private final MongoTemplate mongo;
  private final AtlasSearchProperties properties;
  private final double minSimilarity;
  private final KnowledgeRetriever fallback;

  public AtlasKnowledgeRetriever(
      MongoTemplate mongo,
      AtlasSearchProperties properties,
      double minSimilarity,
      KnowledgeRetriever fallback) {
    this.mongo = mongo;
    this.properties = properties;
    this.minSimilarity = minSimilarity;
    this.fallback = fallback;
  }

  @Override
  public void load(List<KnowledgeChunk> chunks) {
    fallback.load(chunks);
  }

  @Override
  public boolean hasEmbeddings() {
    return fallback.hasEmbeddings();
  }

  @Override
  public List<Hit> search(Query query) {
    try {
      List<KnowledgeChunk> semantic =
          query.vector() == null ? List.of() : run(vectorPipeline(query));
      List<KnowledgeChunk> keyword =
          query.text() == null || query.text().isBlank() ? List.of() : run(textPipeline(query));
      return fuse(semantic, keyword, query.limit());
    } catch (MongoException e) {
      log.warn("Atlas search failed; answering from memory: {}", e.getMessage());
      return fallback.search(query);
    }
  }

  private List<KnowledgeChunk> run(List<Document> pipeline) {
    List<KnowledgeChunk> chunks = new ArrayList<>();
    for (Document doc : mongo.getCollection(AtlasSearchIndexes.COLLECTION).aggregate(pipeline)) {
      chunks.add(mongo.getConverter().read(KnowledgeChunk.class, doc));
    }
    return chunks;
  }

  /**
   * Nearest passages by cosine similarity. Atlas reports cosine as {@code (1 + cos) / 2}, so the
   * in-memory floor {@code minSimilarity} becomes {@code (1 + minSimilarity) / 2}.
   */
  List<Document> vectorPipeline(Query query) {
    List<Double> vector = new ArrayList<>(query.vector().length);
    for (double v : query.vector()) {
      vector.add(v);
    }
    Document stage =
        new Document("index", properties.vectorIndex())
            .append("path", "embedding")
            .append("queryVector", vector)
            .append("numCandidates", properties.numCandidates())
            .append("limit", CANDIDATES);
    Document filter = vectorFilter(query);
    if (!filter.isEmpty()) {
      stage.append("filter", filter);
    }
    return List.of(
        new Document("$vectorSearch", stage),
        new Document("$set", new Document("_score", new Document("$meta", "vectorSearchScore"))),
        new Document(
            "$match", new Document("_score", new Document("$gte", (1 + minSimilarity) / 2))),
        new Document("$project", new Document("embedding", 0).append("_score", 0)));
  }

  private static Document vectorFilter(Query query) {
    List<Document> clauses = new ArrayList<>();
    if (!query.includeDrafts()) {
      clauses.add(new Document("status", Guide.Status.REVIEWED.name()));
    }
    if (query.topic() != null) {
      clauses.add(new Document("tags.topics", query.topic()));
    }
    return switch (clauses.size()) {
      case 0 -> new Document();
      case 1 -> clauses.getFirst();
      default -> new Document("$and", clauses);
    };
  }

  /** Full-text matches on heading (counted double, as in memory) and text. */
  List<Document> textPipeline(Query query) {
    Document compound =
        new Document(
                "should",
                List.of(
                    new Document(
                        "text",
                        new Document("query", query.text())
                            .append("path", "heading")
                            .append("score", new Document("boost", new Document("value", 2)))),
                    new Document(
                        "text", new Document("query", query.text()).append("path", "text"))))
            .append("minimumShouldMatch", 1);
    List<Document> filters = new ArrayList<>();
    if (!query.includeDrafts()) {
      filters.add(
          new Document(
              "equals",
              new Document("path", "status").append("value", Guide.Status.REVIEWED.name())));
    }
    if (query.topic() != null) {
      filters.add(
          new Document(
              "equals", new Document("path", "tags.topics").append("value", query.topic())));
    }
    if (!filters.isEmpty()) {
      compound.append("filter", filters);
    }
    return List.of(
        new Document(
            "$search", new Document("index", properties.textIndex()).append("compound", compound)),
        new Document("$limit", CANDIDATES),
        new Document("$project", new Document("embedding", 0)));
  }

  /** Reciprocal rank fusion of two rankings, best first; ties broken by id. */
  static List<Hit> fuse(List<KnowledgeChunk> semantic, List<KnowledgeChunk> keyword, int limit) {
    Map<String, KnowledgeChunk> chunks = new LinkedHashMap<>();
    Map<String, Double> scores = new HashMap<>();
    Map<String, Set<Match>> matched = new HashMap<>();
    add(semantic, Match.SEMANTIC, chunks, scores, matched);
    add(keyword, Match.KEYWORD, chunks, scores, matched);
    return chunks.keySet().stream()
        .sorted((a, b) -> {
          int byScore = Double.compare(scores.get(b), scores.get(a));
          return byScore != 0 ? byScore : a.compareTo(b);
        })
        .limit(limit)
        .map(id -> new Hit(chunks.get(id), scores.get(id), Set.copyOf(matched.get(id))))
        .toList();
  }

  private static void add(
      List<KnowledgeChunk> ranking,
      Match match,
      Map<String, KnowledgeChunk> chunks,
      Map<String, Double> scores,
      Map<String, Set<Match>> matched) {
    for (int rank = 0; rank < Math.min(CANDIDATES, ranking.size()); rank++) {
      KnowledgeChunk chunk = ranking.get(rank);
      chunks.putIfAbsent(chunk.id(), chunk);
      scores.merge(chunk.id(), 1.0 / (RRF_K + rank + 1), Double::sum);
      matched.computeIfAbsent(chunk.id(), k -> EnumSet.noneOf(Match.class)).add(match);
    }
  }
}
