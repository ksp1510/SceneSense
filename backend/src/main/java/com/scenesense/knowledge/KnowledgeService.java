package com.scenesense.knowledge;

import com.scenesense.ai.EmbeddingProperties;
import com.scenesense.analysis.AiUsageRecord;
import com.scenesense.analysis.AiUsageRepository;
import com.scenesense.analysis.SceneAnalysis;
import com.scenesense.analysis.SceneAnalysisService;
import com.scenesense.common.error.ApiException;
import com.scenesense.common.error.ErrorCode;
import com.scenesense.knowledge.KnowledgeDtos.GuideDto;
import com.scenesense.knowledge.KnowledgeDtos.GuideSummary;
import com.scenesense.knowledge.KnowledgeDtos.RelatedResult;
import com.scenesense.knowledge.KnowledgeDtos.SearchHit;
import com.scenesense.knowledge.KnowledgeDtos.SearchMode;
import com.scenesense.knowledge.KnowledgeDtos.SearchResult;
import com.scenesense.knowledge.KnowledgeDtos.SectionDto;
import com.scenesense.knowledge.KnowledgeDtos.SourceDto;
import com.scenesense.knowledge.KnowledgeDtos.SourceRef;
import com.scenesense.knowledge.KnowledgeDtos.TopicDto;
import com.scenesense.photography.intent.CreativeIntent;
import com.scenesense.security.RateLimiter;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The Learning Centre's reads and search (PHASE-6-PLAN §4). Text is returned as written in the
 * guides; nothing here produces or changes camera settings.
 */
public class KnowledgeService {

  private static final Logger log = LoggerFactory.getLogger(KnowledgeService.class);
  private static final int EXCERPT = 300;

  /** Related reading: sections returned, and how many retrieval results to consider. */
  static final int RELATED = 3;

  private static final int RELATED_CANDIDATES = 12;

  /** Query embeddings kept, so repeated searches and scene queries cost one call. */
  private static final int QUERY_CACHE_SIZE = 500;

  private final KnowledgeLibrary library;
  private final KnowledgeIndex index;
  private final KnowledgeRetriever retriever;
  private final EmbeddingProvider embeddings;
  private final EmbeddingProperties embeddingProperties;
  private final KnowledgeProperties properties;
  private final RateLimiter rateLimiter;
  private final AiUsageRepository usage;
  private final Clock clock;
  private final SceneAnalysisService analyses;
  private final Map<String, double[]> queryCache =
      Collections.synchronizedMap(
          new LinkedHashMap<>(64, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, double[]> eldest) {
              return size() > QUERY_CACHE_SIZE;
            }
          });

  public KnowledgeService(
      KnowledgeLibrary library,
      KnowledgeIndex index,
      KnowledgeRetriever retriever,
      EmbeddingProvider embeddings,
      EmbeddingProperties embeddingProperties,
      KnowledgeProperties properties,
      RateLimiter rateLimiter,
      AiUsageRepository usage,
      Clock clock,
      SceneAnalysisService analyses) {
    this.library = library;
    this.index = index;
    this.retriever = retriever;
    this.embeddings = embeddings;
    this.embeddingProperties = embeddingProperties;
    this.properties = properties;
    this.rateLimiter = rateLimiter;
    this.usage = usage;
    this.clock = clock;
    this.analyses = analyses;
  }

  public List<TopicDto> topics() {
    Map<String, List<GuideSummary>> byTopic =
        library.guides().stream()
            .filter(this::visible)
            .collect(
                Collectors.groupingBy(
                    Guide::topic,
                    Collectors.mapping(
                        g ->
                            new GuideSummary(
                                g.slug(), g.title(), g.summary(), g.status(), g.version()),
                        Collectors.toList())));
    return library.topics().stream()
        .map(t ->
            new TopicDto(t.id(), t.title(), t.summary(), byTopic.getOrDefault(t.id(), List.of())))
        .toList();
  }

  public GuideDto guide(String slug) {
    Guide guide =
        library.guide(slug).filter(this::visible).orElseThrow(KnowledgeService::guideNotFound);
    return new GuideDto(
        guide.slug(),
        guide.title(),
        guide.topic(),
        guide.summary(),
        guide.status(),
        guide.version(),
        guide.sections().stream()
            .map(s -> new SectionDto(s.heading(), s.anchor(), s.blocks(), s.tags()))
            .toList(),
        guide.sources().stream().map(this::sourceRef).toList());
  }

  public SourceDto source(String id) {
    KnowledgeFiles.Source s =
        library
            .source(id)
            .orElseThrow(() -> new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Source not found."));
    return new SourceDto(
        s.id(),
        s.title(),
        s.publisher(),
        s.type().name(),
        s.url(),
        s.version(),
        s.published(),
        s.licence().name(),
        s.ingest(),
        s.manufacturer(),
        s.cameraModels() == null ? List.of() : s.cameraModels());
  }

  public SearchResult search(String userId, String rawQuery, String topic) {
    String query = rawQuery == null ? "" : rawQuery.strip();
    int length = query.codePointCount(0, query.length());
    if (length < 2) {
      throw ApiException.validation("q", "Type at least two characters to search.");
    }
    if (length > properties.maxQueryLength()) {
      throw ApiException.validation(
          "q", "Keep searches under %d characters.".formatted(properties.maxQueryLength()));
    }
    if (topic != null && library.topics().stream().noneMatch(t -> t.id().equals(topic))) {
      throw ApiException.validation("topic", "Unknown topic.");
    }
    allow(userId, "knowledge:search:", "You've searched a lot in a short time. Try again later.");

    index.ensureReady();
    double[] vector = vector(userId, query);
    List<KnowledgeRetriever.Hit> hits =
        retriever.search(
            new KnowledgeRetriever.Query(
                query, vector, topic, properties.showDrafts(), properties.maxResults()));
    return new SearchResult(query, mode(vector), hits.stream().map(this::hit).toList());
  }

  /**
   * Up to three guide sections for the user's scene and intent (PHASE-6-PLAN K9). The query is
   * built from the scene's category, challenges and the intent, never from the user's own text.
   * Candidates are what retrieval finds plus every section tagged with the scene, intent or a
   * challenge; they are ranked by how many of those tags match, then by retrieval order, one per
   * guide. Owner only: another user's analysis is not found.
   */
  public RelatedResult related(String userId, String sceneAnalysisId, CreativeIntent intent) {
    SceneAnalysis analysis = analyses.get(userId, sceneAnalysisId);
    CreativeIntent chosen = intent == null ? CreativeIntent.BALANCED : intent;
    allow(
        userId,
        "knowledge:related:",
        "You've asked for a lot of reading in a short time. Try again later.");

    String scene = analysis.facts().sceneCategory().name();
    List<String> challenges = analysis.facts().challenges().stream().map(Enum::name).toList();
    List<String> words = new ArrayList<>();
    words.add(words(scene));
    challenges.forEach(c -> words.add(words(c)));
    words.add(words(chosen.name()));
    String query = String.join(" ", words);

    index.ensureReady();
    double[] vector = vector(userId, query);
    List<KnowledgeRetriever.Hit> hits =
        retriever.search(
            new KnowledgeRetriever.Query(
                query, vector, null, properties.showDrafts(), RELATED_CANDIDATES));
    // Candidates: what retrieval found, plus every section tagged with the scene, the intent or
    // one of the challenges, so a tagged section is never missed for want of matching words.
    Map<String, Integer> retrievalRank = new HashMap<>();
    Map<String, KnowledgeRetriever.Hit> candidates = new LinkedHashMap<>();
    for (int i = 0; i < hits.size(); i++) {
      retrievalRank.put(hits.get(i).chunk().id(), i);
      candidates.put(hits.get(i).chunk().id(), hits.get(i));
    }
    for (KnowledgeChunk chunk : index.chunks()) {
      boolean visible = properties.showDrafts() || chunk.status() == Guide.Status.REVIEWED;
      if (visible
          && !candidates.containsKey(chunk.id())
          && tagScore(chunk.tags(), scene, challenges, chosen.name()) > 0) {
        candidates.put(chunk.id(), new KnowledgeRetriever.Hit(chunk, 0, Set.of()));
      }
    }
    List<KnowledgeRetriever.Hit> ranked = new ArrayList<>(candidates.values());
    ranked.sort(
        Comparator.comparingInt((KnowledgeRetriever.Hit h) ->
                -tagScore(h.chunk().tags(), scene, challenges, chosen.name()))
            .thenComparingInt(h -> retrievalRank.getOrDefault(h.chunk().id(), Integer.MAX_VALUE))
            .thenComparing(h -> h.chunk().id()));
    Set<String> usedGuides = new HashSet<>();
    List<SearchHit> items =
        ranked.stream()
            .filter(h -> usedGuides.add(h.chunk().guideSlug()))
            .limit(RELATED)
            .map(this::hit)
            .toList();
    return new RelatedResult(analysis.id(), chosen.name(), mode(vector), items);
  }

  private static int tagScore(
      KnowledgeChunk.Tags tags, String scene, List<String> challenges, String intent) {
    int score = tags.scenes().contains(scene) ? 2 : 0;
    score += tags.intents().contains(intent) ? 2 : 0;
    score += (int) challenges.stream().filter(tags.challenges()::contains).count();
    return score;
  }

  private static String words(String enumName) {
    return enumName.toLowerCase(Locale.ROOT).replace('_', ' ');
  }

  private void allow(String userId, String prefix, String message) {
    RateLimiter.Decision decision =
        rateLimiter.tryAcquire(properties.searchPerUser(), prefix + userId);
    if (!decision.allowed()) {
      throw new ApiException(
          ErrorCode.RATE_LIMITED, message, List.of(), decision.retryAfterSeconds());
    }
  }

  /** The query's vector, or null for keyword matching. Cached by query text. */
  private double[] vector(String userId, String query) {
    if (!embeddings.available() || !retriever.hasEmbeddings()) {
      return null;
    }
    String key = query.toLowerCase(Locale.ROOT);
    double[] cached = queryCache.get(key);
    if (cached != null) {
      return cached;
    }
    double[] vector = embedQuery(userId, query);
    if (vector != null) {
      queryCache.put(key, vector);
    }
    return vector;
  }

  private static SearchMode mode(double[] vector) {
    return vector != null ? SearchMode.SEMANTIC_AND_KEYWORD : SearchMode.KEYWORD_ONLY;
  }

  private SearchHit hit(KnowledgeRetriever.Hit h) {
    KnowledgeChunk c = h.chunk();
    String title = library.guide(c.guideSlug()).map(Guide::title).orElse(c.guideSlug());
    return new SearchHit(
        c.guideSlug(),
        title,
        c.heading(),
        c.anchor(),
        excerpt(c.text()),
        c.status(),
        sourceRef(c.sourceId()),
        h.matchedBy().stream().sorted().toList());
  }

  /** The query's embedding, or null (keyword search) when it can't be computed. */
  private double[] embedQuery(String userId, String query) {
    try {
      EmbeddingProvider.Result result = embeddings.embedQuery(query);
      record(userId, AiUsageRecord.Outcome.SUCCESS, result);
      return result.vectors().getFirst();
    } catch (EmbeddingProvider.EmbeddingException e) {
      log.warn("Query embedding failed; searching by keywords: {}", e.getMessage());
      try {
        usage.save(
            new AiUsageRecord(
                null,
                userId,
                AiUsageRecord.Operation.EMBEDDING,
                AiUsageRecord.Outcome.UNAVAILABLE,
                "openai",
                embeddingProperties.model(),
                0,
                0,
                null,
                0,
                e.attempts(),
                null,
                clock.instant()));
      } catch (RuntimeException ignored) {
        log.error("Could not record AI usage", ignored);
      }
      return null;
    }
  }

  private void record(String userId, AiUsageRecord.Outcome outcome, EmbeddingProvider.Result r) {
    try {
      usage.save(
          new AiUsageRecord(
              null,
              userId,
              AiUsageRecord.Operation.EMBEDDING,
              outcome,
              r.provider(),
              r.model(),
              r.inputTokens(),
              0,
              r.estimatedCostUsd(),
              r.latency().toMillis(),
              r.attempts(),
              null,
              clock.instant()));
    } catch (RuntimeException e) {
      log.error("Could not record AI usage", e);
    }
  }

  private boolean visible(Guide guide) {
    return properties.showDrafts() || guide.status() == Guide.Status.REVIEWED;
  }

  private SourceRef sourceRef(String id) {
    KnowledgeFiles.Source s = library.source(id).orElseThrow();
    return new SourceRef(s.id(), s.title(), s.publisher(), s.url(), s.type().name());
  }

  static String excerpt(String text) {
    String flat = text.replaceAll("\\s+", " ").strip();
    if (flat.length() <= EXCERPT) {
      return flat;
    }
    int cut = flat.lastIndexOf(' ', EXCERPT);
    return flat.substring(0, cut > EXCERPT / 2 ? cut : EXCERPT) + "…";
  }

  private static ApiException guideNotFound() {
    return new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Guide not found.");
  }
}
