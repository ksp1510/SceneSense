package com.scenesense.knowledge;

import com.scenesense.ai.EmbeddingProperties;
import com.scenesense.analysis.AiUsageRecord;
import com.scenesense.analysis.AiUsageRepository;
import com.scenesense.common.error.ApiException;
import com.scenesense.common.error.ErrorCode;
import com.scenesense.knowledge.KnowledgeDtos.GuideDto;
import com.scenesense.knowledge.KnowledgeDtos.GuideSummary;
import com.scenesense.knowledge.KnowledgeDtos.SearchHit;
import com.scenesense.knowledge.KnowledgeDtos.SearchMode;
import com.scenesense.knowledge.KnowledgeDtos.SearchResult;
import com.scenesense.knowledge.KnowledgeDtos.SectionDto;
import com.scenesense.knowledge.KnowledgeDtos.SourceDto;
import com.scenesense.knowledge.KnowledgeDtos.SourceRef;
import com.scenesense.knowledge.KnowledgeDtos.TopicDto;
import com.scenesense.security.RateLimiter;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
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

  private final KnowledgeLibrary library;
  private final KnowledgeIndex index;
  private final KnowledgeRetriever retriever;
  private final EmbeddingProvider embeddings;
  private final EmbeddingProperties embeddingProperties;
  private final KnowledgeProperties properties;
  private final RateLimiter rateLimiter;
  private final AiUsageRepository usage;
  private final Clock clock;

  public KnowledgeService(
      KnowledgeLibrary library,
      KnowledgeIndex index,
      KnowledgeRetriever retriever,
      EmbeddingProvider embeddings,
      EmbeddingProperties embeddingProperties,
      KnowledgeProperties properties,
      RateLimiter rateLimiter,
      AiUsageRepository usage,
      Clock clock) {
    this.library = library;
    this.index = index;
    this.retriever = retriever;
    this.embeddings = embeddings;
    this.embeddingProperties = embeddingProperties;
    this.properties = properties;
    this.rateLimiter = rateLimiter;
    this.usage = usage;
    this.clock = clock;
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
    RateLimiter.Decision decision =
        rateLimiter.tryAcquire(properties.searchPerUser(), "knowledge:search:" + userId);
    if (!decision.allowed()) {
      throw new ApiException(
          ErrorCode.RATE_LIMITED,
          "You've searched a lot in a short time. Try again later.",
          List.of(),
          decision.retryAfterSeconds());
    }

    index.ensureReady();
    double[] vector = null;
    if (embeddings.available() && retriever.hasEmbeddings()) {
      vector = embedQuery(userId, query);
    }
    List<KnowledgeRetriever.Hit> hits =
        retriever.search(
            new KnowledgeRetriever.Query(
                query, vector, topic, properties.showDrafts(), properties.maxResults()));
    Map<String, Guide> guides =
        library.guides().stream().collect(Collectors.toMap(Guide::slug, Function.identity()));
    List<SearchHit> items =
        hits.stream()
            .filter(h -> guides.containsKey(h.chunk().guideSlug()))
            .map(h ->
                new SearchHit(
                    h.chunk().guideSlug(),
                    guides.get(h.chunk().guideSlug()).title(),
                    h.chunk().heading(),
                    h.chunk().anchor(),
                    excerpt(h.chunk().text()),
                    h.chunk().status(),
                    sourceRef(h.chunk().sourceId()),
                    h.matchedBy().stream().sorted().toList()))
            .toList();
    return new SearchResult(
        query, vector != null ? SearchMode.SEMANTIC_AND_KEYWORD : SearchMode.KEYWORD_ONLY, items);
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
