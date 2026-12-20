package com.scenesense.knowledge;

import com.scenesense.ai.EmbeddingProperties;
import com.scenesense.analysis.AiUsageRecord;
import com.scenesense.analysis.AiUsageRepository;
import com.scenesense.analysis.SceneAnalysis;
import com.scenesense.analysis.SceneAnalysisProvider.Call;
import com.scenesense.analysis.SceneAnalysisService;
import com.scenesense.common.error.ApiException;
import com.scenesense.common.error.ErrorCode;
import com.scenesense.knowledge.KnowledgeDtos.AnswerParagraph;
import com.scenesense.knowledge.KnowledgeDtos.AnswerResult;
import com.scenesense.knowledge.KnowledgeDtos.Citation;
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
import com.scenesense.users.UserService;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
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
  private final AnswerProvider answers;
  private final UserService users;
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
      SceneAnalysisService analyses,
      AnswerProvider answers,
      UserService users) {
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
    this.answers = answers;
    this.users = users;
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

  /**
   * Ask SceneSense (PHASE-6-PLAN K8): an answer written only from the guide passages retrieval
   * finds, with every paragraph citing them. Nothing is sent to the model when no passage is found.
   * Paragraphs without a valid citation are dropped, and an answer left with none is NOT_COVERED.
   * The question is never stored, logged or cached: its embedding is computed for this request
   * only.
   */
  public AnswerResult ask(String userId, String rawQuestion) {
    // A paid call: a disabled account's unexpired token must not reach it.
    users.requireActive(userId);
    String question = rawQuestion == null ? "" : rawQuestion.strip().replaceAll("\\s+", " ");
    int length = question.codePointCount(0, question.length());
    if (length < 3) {
      throw ApiException.validation("question", "Type a question of at least three characters.");
    }
    if (length > properties.maxQuestionLength()) {
      throw ApiException.validation(
          "question",
          "Keep questions under %d characters.".formatted(properties.maxQuestionLength()));
    }
    if (!answers.available()) {
      throw new ApiException(
          ErrorCode.ANSWER_UNAVAILABLE,
          "Ask SceneSense isn't set up on this server. Searching the guides still works.");
    }
    RateLimiter.Decision decision =
        rateLimiter.tryAcquire(properties.askPerUser(), "knowledge:ask:" + userId);
    if (!decision.allowed()) {
      throw new ApiException(
          ErrorCode.RATE_LIMITED,
          "You've asked a lot of questions in a short time. Try again later.",
          List.of(),
          decision.retryAfterSeconds());
    }

    index.ensureReady();
    // Not through the query cache, which would keep the question's text in memory.
    double[] vector =
        embeddings.available() && retriever.hasEmbeddings() ? embedQuery(userId, question) : null;
    List<KnowledgeRetriever.Hit> hits =
        retriever.search(
            new KnowledgeRetriever.Query(
                question, vector, null, properties.showDrafts(), properties.answerPassages()));
    if (hits.isEmpty()) {
      return notCovered(question, vector);
    }
    List<AnswerProvider.Passage> passages =
        hits.stream()
            .map(h ->
                new AnswerProvider.Passage(
                    guideTitle(h.chunk().guideSlug()), h.chunk().heading(), h.chunk().text()))
            .toList();

    Instant started = clock.instant();
    AnswerProvider.Result result;
    try {
      result = answers.answer(question, passages);
    } catch (AnswerProvider.AnswerException e) {
      // The failure only: a provider's error message could quote the question.
      log.warn(
          "Answer failed ({}, response {})",
          e.failure(),
          e.call() == null ? "none" : e.call().responseId());
      recordAnswer(userId, answerOutcome(e.failure()), e.call(), started);
      throw answerError(e.failure());
    }
    recordAnswer(userId, AiUsageRecord.Outcome.SUCCESS, result.call(), started);
    if (result.status() != AnswerProvider.Status.ANSWERED) {
      return notCovered(question, vector);
    }

    // Number the cited passages in order of first citation; drop paragraphs that cite nothing.
    Map<Integer, Integer> numbers = new LinkedHashMap<>();
    List<AnswerParagraph> paragraphs = new ArrayList<>();
    for (AnswerProvider.Paragraph paragraph : result.paragraphs()) {
      List<Integer> cited =
          paragraph.passages().stream()
              .filter(n -> n >= 1 && n <= hits.size())
              .distinct()
              .map(n -> numbers.computeIfAbsent(n, k -> numbers.size() + 1))
              .toList();
      if (!cited.isEmpty()) {
        paragraphs.add(new AnswerParagraph(paragraph.text(), cited));
      }
    }
    if (paragraphs.isEmpty()) {
      log.info("Answer cited no passage; shown as not covered");
      return notCovered(question, vector);
    }
    List<Citation> citations = new ArrayList<>();
    numbers.forEach((passage, number) -> {
      KnowledgeChunk c = hits.get(passage - 1).chunk();
      citations.add(
          new Citation(
              number,
              c.guideSlug(),
              guideTitle(c.guideSlug()),
              c.heading(),
              c.anchor(),
              c.status(),
              sourceRef(c.sourceId())));
    });
    boolean drafts = citations.stream().anyMatch(c -> c.status() != Guide.Status.REVIEWED);
    return new AnswerResult(
        question, AnswerProvider.Status.ANSWERED, mode(vector), paragraphs, citations, drafts);
  }

  private static AnswerResult notCovered(String question, double[] vector) {
    return new AnswerResult(
        question, AnswerProvider.Status.NOT_COVERED, mode(vector), List.of(), List.of(), false);
  }

  private String guideTitle(String slug) {
    return library.guide(slug).map(Guide::title).orElse(slug);
  }

  private void recordAnswer(
      String userId, AiUsageRecord.Outcome outcome, Call call, Instant started) {
    try {
      usage.save(
          new AiUsageRecord(
              null,
              userId,
              AiUsageRecord.Operation.KNOWLEDGE_ANSWER,
              outcome,
              call == null ? "openai" : call.provider(),
              call == null ? null : call.model(),
              call == null ? 0 : call.inputTokens(),
              call == null ? 0 : call.outputTokens(),
              call == null ? null : call.estimatedCostUsd(),
              call == null
                  ? Duration.between(started, clock.instant()).toMillis()
                  : call.latency().toMillis(),
              call == null ? 0 : call.attempts(),
              null,
              clock.instant()));
    } catch (RuntimeException e) {
      log.error("Could not record AI usage", e);
    }
  }

  private static AiUsageRecord.Outcome answerOutcome(AnswerProvider.Failure failure) {
    return switch (failure) {
      case REFUSED -> AiUsageRecord.Outcome.REFUSED;
      case INCOMPLETE -> AiUsageRecord.Outcome.INCOMPLETE;
      case INVALID_OUTPUT -> AiUsageRecord.Outcome.INVALID_OUTPUT;
      case TIMEOUT -> AiUsageRecord.Outcome.TIMEOUT;
      case UNAVAILABLE, NOT_CONFIGURED -> AiUsageRecord.Outcome.UNAVAILABLE;
    };
  }

  private static ApiException answerError(AnswerProvider.Failure failure) {
    return switch (failure) {
      case NOT_CONFIGURED ->
          new ApiException(
              ErrorCode.ANSWER_UNAVAILABLE,
              "Ask SceneSense isn't set up on this server. Searching the guides still works.");
      case UNAVAILABLE ->
          new ApiException(
              ErrorCode.ANSWER_UNAVAILABLE,
              "The answer service is busy or unavailable. Try again shortly, or search the guides.",
              List.of(),
              30L);
      case TIMEOUT ->
          new ApiException(
              ErrorCode.ANSWER_TIMEOUT, "The answer took too long. Try again shortly.");
      case REFUSED ->
          new ApiException(
              ErrorCode.ANSWER_REFUSED,
              "SceneSense can't answer that question. Try asking about a photography topic.");
      case INCOMPLETE, INVALID_OUTPUT ->
          new ApiException(
              ErrorCode.ANSWER_FAILED, "SceneSense couldn't write an answer this time. Try again.");
    };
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
    String title = guideTitle(c.guideSlug());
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
