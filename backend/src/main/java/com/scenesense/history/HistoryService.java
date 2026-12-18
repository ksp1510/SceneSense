package com.scenesense.history;

import com.scenesense.analysis.AiUsageRecord;
import com.scenesense.analysis.SceneAnalysis;
import com.scenesense.analysis.SceneAnalysisResponse;
import com.scenesense.analysis.SceneAnalysisResponse.SavedSummary;
import com.scenesense.common.error.ApiException;
import com.scenesense.common.error.ErrorCode;
import com.scenesense.history.HistoryDtos.FeedbackRequest;
import com.scenesense.history.HistoryDtos.HistoryItem;
import com.scenesense.history.HistoryDtos.HistoryPage;
import com.scenesense.recommendation.CreateRecommendationRequest;
import com.scenesense.recommendation.RecommendationResponse;
import com.scenesense.recommendation.RecommendationService;
import com.scenesense.security.RateLimiter;
import com.scenesense.users.UserService;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.bson.types.ObjectId;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * The user's history (PHASE-7-PLAN): their analyses, the recommendations they saved, notes,
 * feedback, thumbnails and deletion. Every query is filtered by the owner, so another user's data
 * is "not found". Deletions are never rate-limited: a user can always remove their data (H6).
 */
@Service
public class HistoryService {

  private static final TypeReference<Map<String, Object>> MAP = new TypeReference<>() {};
  private static final int NOTE_EXCERPT = 120;

  private final MongoTemplate mongo;
  private final SavedRecommendationRepository saved;
  private final RecommendationService recommendations;
  private final HistoryProperties properties;
  private final RateLimiter rateLimiter;
  private final UserService users;
  private final JsonMapper json;
  private final Clock clock;

  public HistoryService(
      MongoTemplate mongo,
      SavedRecommendationRepository saved,
      RecommendationService recommendations,
      HistoryProperties properties,
      RateLimiter rateLimiter,
      UserService users,
      JsonMapper json,
      Clock clock) {
    this.mongo = mongo;
    this.saved = saved;
    this.recommendations = recommendations;
    this.properties = properties;
    this.rateLimiter = rateLimiter;
    this.users = users;
    this.json = json;
    this.clock = clock;
  }

  // --- Analyses ----------------------------------------------------------------------------

  /** The user's analyses, newest first, a page at a time (H1). */
  public HistoryPage list(String userId, String cursor, Integer limit, boolean favouritesOnly) {
    users.requireActive(userId);
    int size = limit == null ? properties.pageSize() : limit;
    if (size < 1 || size > properties.maxPageSize()) {
      throw ApiException.validation(
          "limit", "Ask for 1 to %d analyses at a time.".formatted(properties.maxPageSize()));
    }
    Criteria owner = Criteria.where("userId").is(userId);
    if (favouritesOnly) {
      List<String> ids =
          mongo.findDistinct(
              Query.query(Criteria.where("userId").is(userId).and("favourite").is(true)),
              "sceneAnalysisId",
              SavedRecommendation.class,
              String.class);
      owner =
          owner.and("id").in(ids.stream().filter(ObjectId::isValid).map(ObjectId::new).toList());
    }
    long total = mongo.count(Query.query(owner), SceneAnalysis.class);

    Query page = Query.query(owner);
    if (cursor != null && !cursor.isBlank()) {
      Cursor c = Cursor.decode(cursor);
      page.addCriteria(
          new Criteria()
              .orOperator(
                  Criteria.where("createdAt").lt(c.createdAt()),
                  Criteria.where("createdAt").is(c.createdAt()).and("id").lt(c.id())));
    }
    page.with(Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"))).limit(size + 1);
    page.fields().exclude("thumbnail.data").exclude("facts.observations");
    List<SceneAnalysis> found = mongo.find(page, SceneAnalysis.class);
    boolean more = found.size() > size;
    List<SceneAnalysis> shown = more ? found.subList(0, size) : found;

    Map<String, long[]> counts = counts(userId, shown.stream().map(SceneAnalysis::id).toList());
    List<HistoryItem> items =
        shown.stream()
            .map(a -> {
              long[] n = counts.getOrDefault(a.id(), new long[2]);
              return new HistoryItem(
                  a.id(),
                  a.createdAt(),
                  a.facts().sceneCategory().name(),
                  a.facts().primarySubject().description(),
                  a.hasThumbnail(),
                  excerpt(a.note()),
                  n[0],
                  n[1]);
            })
            .toList();
    String next = more ? Cursor.of(shown.getLast()).encode() : null;
    return new HistoryPage(items, next, total);
  }

  /** Saved and starred counts for the analyses on a page. */
  private Map<String, long[]> counts(String userId, List<String> analysisIds) {
    Map<String, long[]> counts = new HashMap<>();
    if (analysisIds.isEmpty()) {
      return counts;
    }
    Query q =
        Query.query(Criteria.where("userId").is(userId).and("sceneAnalysisId").in(analysisIds));
    q.fields().include("sceneAnalysisId").include("favourite");
    for (SavedRecommendation s : mongo.find(q, SavedRecommendation.class)) {
      long[] n = counts.computeIfAbsent(s.sceneAnalysisId(), k -> new long[2]);
      n[0]++;
      if (s.favourite()) {
        n[1]++;
      }
    }
    return counts;
  }

  /** One analysis with its note and the summaries of its saved recommendations. */
  public SceneAnalysisResponse detail(String userId, String id) {
    SceneAnalysis analysis = analysis(userId, id, true);
    return SceneAnalysisResponse.from(analysis, summaries(userId, analysis.id()));
  }

  private List<SavedSummary> summaries(String userId, String analysisId) {
    Query q =
        Query.query(Criteria.where("userId").is(userId).and("sceneAnalysisId").is(analysisId))
            .with(Sort.by(Sort.Order.desc("createdAt")));
    q.fields().exclude("request").exclude("response");
    return mongo.find(q, SavedRecommendation.class).stream()
        .map(s ->
            new SavedSummary(
                s.id(),
                s.createdAt(),
                s.intent(),
                s.equipmentLabel(),
                s.engineVersion(),
                s.favourite(),
                s.feedback() != null))
        .toList();
  }

  public SceneAnalysisResponse setNote(String userId, String id, String raw) {
    analysis(userId, id, false);
    allowWrite(userId);
    String note = raw == null || raw.isBlank() ? null : raw.strip();
    if (note != null && note.codePointCount(0, note.length()) > properties.maxNoteLength()) {
      throw ApiException.validation(
          "note", "Keep the note under %d characters.".formatted(properties.maxNoteLength()));
    }
    mongo.updateFirst(
        owned(userId, id),
        new Update().set("note", note).set("updatedAt", now()),
        SceneAnalysis.class);
    return detail(userId, id);
  }

  public SceneAnalysis.Thumbnail thumbnail(String userId, String id) {
    SceneAnalysis analysis = analysis(userId, id, true);
    if (analysis.thumbnail() == null) {
      throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "This analysis has no thumbnail.");
    }
    return analysis.thumbnail();
  }

  public void deleteThumbnail(String userId, String id) {
    analysis(userId, id, false);
    mongo.updateFirst(
        owned(userId, id),
        new Update().set("thumbnail", null).set("updatedAt", now()),
        SceneAnalysis.class);
  }

  /** The analysis and everything attached to it (H6). Cost records stay, unlinked. */
  public void deleteAnalysis(String userId, String id) {
    analysis(userId, id, false);
    mongo.remove(
        Query.query(Criteria.where("userId").is(userId).and("sceneAnalysisId").is(id)),
        SavedRecommendation.class);
    mongo.remove(owned(userId, id), SceneAnalysis.class);
    mongo.updateMulti(
        Query.query(Criteria.where("userId").is(userId).and("analysisId").is(id)),
        new Update().set("analysisId", null),
        AiUsageRecord.class);
  }

  /** Every analysis and saved recommendation the user has (H6). */
  public void deleteAll(String userId, String confirm) {
    users.requireActive(userId);
    if (!"all".equals(confirm)) {
      throw ApiException.validation("confirm", "Confirm deleting all history with confirm=all.");
    }
    mongo.remove(Query.query(Criteria.where("userId").is(userId)), SavedRecommendation.class);
    mongo.remove(Query.query(Criteria.where("userId").is(userId)), SceneAnalysis.class);
    mongo.updateMulti(
        Query.query(Criteria.where("userId").is(userId).and("analysisId").ne(null)),
        new Update().set("analysisId", null),
        AiUsageRecord.class);
  }

  // --- Saved recommendations ---------------------------------------------------------------

  /**
   * Keeps a recommendation (H2). The server runs the engine for the request itself, so only
   * settings the engine produced are ever stored as a recommendation.
   */
  public SavedRecommendation save(String userId, CreateRecommendationRequest request) {
    users.requireActive(userId);
    allowWrite(userId);
    // Ownership and validation come from the engine run: another user's analysis is not found.
    RecommendationResponse response = recommendations.recommend(userId, request);
    if (saved.countByUserIdAndSceneAnalysisId(userId, response.sceneAnalysisId())
        >= properties.maxSavedPerAnalysis()) {
      throw new ApiException(
          ErrorCode.CONFLICT,
          "You can keep up to %d recommendations for one scene. Delete one to save another."
              .formatted(properties.maxSavedPerAnalysis()));
    }
    Instant now = now();
    var equipment = response.equipment();
    return saved.save(
        new SavedRecommendation(
            null,
            userId,
            response.sceneAnalysisId(),
            json.convertValue(request, MAP),
            json.convertValue(response, MAP),
            response.intent(),
            response.engineVersion(),
            response.intentVersion(),
            response.heuristicsVersion(),
            equipment.cameraName() + " with " + equipment.lensName(),
            false,
            null,
            now,
            now));
  }

  public SavedRecommendation get(String userId, String id) {
    users.requireActive(userId);
    return saved
        .findByIdAndUserId(id, userId)
        .orElseThrow(() ->
            new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Saved recommendation not found."));
  }

  public SavedRecommendation setFavourite(String userId, String id, boolean favourite) {
    get(userId, id);
    allowWrite(userId);
    return update(userId, id, new Update().set("favourite", favourite));
  }

  public SavedRecommendation setFeedback(String userId, String id, FeedbackRequest request) {
    get(userId, id);
    allowWrite(userId);
    String comment =
        request.comment() == null || request.comment().isBlank() ? null : request.comment().strip();
    if (comment != null
        && comment.codePointCount(0, comment.length()) > properties.maxFeedbackCommentLength()) {
      throw ApiException.validation(
          "comment",
          "Keep the comment under %d characters.".formatted(properties.maxFeedbackCommentLength()));
    }
    var feedback =
        new SavedRecommendation.Feedback(EnumSet.copyOf(request.outcomes()), comment, now());
    return update(userId, id, new Update().set("feedback", feedback));
  }

  public void deleteSaved(String userId, String id) {
    get(userId, id);
    mongo.remove(
        Query.query(Criteria.where("id").is(id).and("userId").is(userId)),
        SavedRecommendation.class);
  }

  private SavedRecommendation update(String userId, String id, Update update) {
    mongo.updateFirst(
        Query.query(Criteria.where("id").is(id).and("userId").is(userId)),
        update.set("updatedAt", now()),
        SavedRecommendation.class);
    return get(userId, id);
  }

  // --- Helpers ----------------------------------------------------------------------------

  private SceneAnalysis analysis(String userId, String id, boolean withThumbnail) {
    users.requireActive(userId);
    if (id == null || !ObjectId.isValid(id)) {
      throw notFound();
    }
    Query q = owned(userId, id);
    if (!withThumbnail) {
      q.fields().exclude("thumbnail.data");
    }
    SceneAnalysis analysis = mongo.findOne(q, SceneAnalysis.class);
    if (analysis == null) {
      throw notFound();
    }
    return analysis;
  }

  private static Query owned(String userId, String id) {
    return Query.query(Criteria.where("id").is(id).and("userId").is(userId));
  }

  private static ApiException notFound() {
    return new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Scene analysis not found.");
  }

  private void allowWrite(String userId) {
    RateLimiter.Decision decision =
        rateLimiter.tryAcquire(properties.writesPerUser(), "history:user:" + userId);
    if (!decision.allowed()) {
      throw new ApiException(
          ErrorCode.RATE_LIMITED,
          "You've made a lot of changes to your history. Try again later.",
          List.of(),
          decision.retryAfterSeconds());
    }
  }

  private Instant now() {
    return clock.instant();
  }

  private static String excerpt(String note) {
    if (note == null) {
      return null;
    }
    return note.codePointCount(0, note.length()) <= NOTE_EXCERPT
        ? note
        : note.substring(0, note.offsetByCodePoints(0, NOTE_EXCERPT - 1)) + "…";
  }

  /** Where the next page starts: the last analysis shown. Opaque to clients. */
  private record Cursor(Instant createdAt, ObjectId id) {

    static Cursor of(SceneAnalysis a) {
      return new Cursor(a.createdAt(), new ObjectId(a.id()));
    }

    String encode() {
      String raw = createdAt.toEpochMilli() + ":" + id.toHexString();
      return Base64.getUrlEncoder()
          .withoutPadding()
          .encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    static Cursor decode(String value) {
      try {
        String raw = new String(Base64.getUrlDecoder().decode(value), StandardCharsets.UTF_8);
        String[] parts = raw.split(":", 2);
        return new Cursor(Instant.ofEpochMilli(Long.parseLong(parts[0])), new ObjectId(parts[1]));
      } catch (RuntimeException e) {
        throw ApiException.validation("cursor", "This page link is no longer valid.");
      }
    }
  }
}
