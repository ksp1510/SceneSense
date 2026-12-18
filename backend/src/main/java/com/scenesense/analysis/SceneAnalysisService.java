package com.scenesense.analysis;

import com.scenesense.analysis.AiUsageRecord.Operation;
import com.scenesense.analysis.AiUsageRecord.Outcome;
import com.scenesense.analysis.SceneAnalysisException.Failure;
import com.scenesense.analysis.SceneAnalysisProvider.Call;
import com.scenesense.analysis.SceneAnalysisProvider.SceneImage;
import com.scenesense.analysis.scene.SceneFactsVersions;
import com.scenesense.common.error.ApiException;
import com.scenesense.common.error.ErrorCode;
import com.scenesense.security.RateLimiter;
import com.scenesense.users.UserService;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/**
 * Validates an upload, asks the provider for scene facts, stores the result and records what the
 * request cost. The image is passed through and never stored.
 */
@Service
public class SceneAnalysisService {

  private static final Logger log = LoggerFactory.getLogger(SceneAnalysisService.class);

  private final SceneAnalysisProvider provider;
  private final ImageValidator imageValidator;
  private final SceneAnalysisRepository analyses;
  private final AiUsageRepository usage;
  private final UserService users;
  private final RateLimiter rateLimiter;
  private final SceneAnalysisProperties properties;
  private final Clock clock;

  public SceneAnalysisService(
      SceneAnalysisProvider provider,
      ImageValidator imageValidator,
      SceneAnalysisRepository analyses,
      AiUsageRepository usage,
      UserService users,
      RateLimiter rateLimiter,
      SceneAnalysisProperties properties,
      Clock clock) {
    this.provider = provider;
    this.imageValidator = imageValidator;
    this.analyses = analyses;
    this.usage = usage;
    this.users = users;
    this.rateLimiter = rateLimiter;
    this.properties = properties;
    this.clock = clock;
  }

  public SceneAnalysis create(String userId, MultipartFile file, String additionalContext) {
    return create(userId, file, additionalContext, null, false);
  }

  /**
   * @param thumbnailFile a small thumbnail, kept only when {@code keepThumbnail} is true: the
   *     user's consent for this analysis (PHASE-7-PLAN H4)
   */
  public SceneAnalysis create(
      String userId,
      MultipartFile file,
      String additionalContext,
      MultipartFile thumbnailFile,
      boolean keepThumbnail) {
    users.requireActive(userId);
    RateLimiter.Decision decision =
        rateLimiter.tryAcquire(properties.perUser(), "analysis:user:" + userId);
    if (!decision.allowed()) {
      throw new ApiException(
          ErrorCode.RATE_LIMITED,
          "You've reached the limit for scene analyses. Try again later.",
          List.of(),
          decision.retryAfterSeconds());
    }
    String context = normaliseContext(additionalContext);
    SceneImage image = imageValidator.validate(file);
    SceneAnalysis.Thumbnail thumbnail = thumbnail(thumbnailFile, keepThumbnail);

    Instant started = clock.instant();
    SceneAnalysisProvider.Result result;
    try {
      result = provider.analyse(image, context);
    } catch (SceneAnalysisException e) {
      if (e.failure() != Failure.NOT_CONFIGURED) {
        log.warn("Scene analysis failed ({}): {}", e.failure(), e.getMessage());
        record(userId, outcomeOf(e.failure()), e.call(), started, null);
      }
      throw toApiException(e.failure());
    }

    SceneAnalysis saved =
        analyses.save(
            new SceneAnalysis(
                null,
                userId,
                clock.instant(),
                result.facts(),
                context,
                new SceneAnalysis.ImageInfo(
                    image.mimeType(), image.width(), image.height(), image.bytes().length),
                result.call().provider(),
                result.call().model(),
                SceneFactsVersions.PROMPT,
                SceneFactsVersions.SCHEMA,
                result.call().responseId(),
                null,
                thumbnail,
                null));
    record(userId, Outcome.SUCCESS, result.call(), started, saved.id());
    return saved;
  }

  public SceneAnalysis get(String userId, String id) {
    users.requireActive(userId);
    return analyses
        .findByIdAndUserId(id, userId)
        .orElseThrow(
            () -> new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Scene analysis not found."));
  }

  /** Checked before the paid model call, so a bad thumbnail costs nothing. */
  private SceneAnalysis.Thumbnail thumbnail(MultipartFile file, boolean keep) {
    boolean sent = file != null && !file.isEmpty();
    if (sent && !keep) {
      throw ApiException.validation(
          "thumbnail", "A thumbnail is only kept when you choose to keep one.");
    }
    if (keep && !sent) {
      throw ApiException.validation(
          "thumbnail", "Choosing to keep a thumbnail needs the thumbnail.");
    }
    if (!sent) {
      return null;
    }
    SceneImage image = imageValidator.validateThumbnail(file);
    return new SceneAnalysis.Thumbnail(
        image.mimeType(), image.width(), image.height(), image.bytes().length, image.bytes());
  }

  private String normaliseContext(String raw) {
    if (raw == null || raw.isBlank()) {
      return null;
    }
    String context = raw.strip();
    if (context.codePointCount(0, context.length()) > properties.maxContextLength()) {
      throw ApiException.validation(
          "additionalContext",
          "Keep the description under %d characters.".formatted(properties.maxContextLength()));
    }
    return context;
  }

  private void record(String userId, Outcome outcome, Call call, Instant started, String id) {
    long latencyMs =
        call != null
            ? call.latency().toMillis()
            : Duration.between(started, clock.instant()).toMillis();
    try {
      usage.save(
          new AiUsageRecord(
              null,
              userId,
              Operation.SCENE_ANALYSIS,
              outcome,
              call != null ? call.provider() : null,
              call != null ? call.model() : null,
              call != null ? call.inputTokens() : 0,
              call != null ? call.outputTokens() : 0,
              call != null ? call.estimatedCostUsd() : null,
              latencyMs,
              call != null ? call.attempts() : 0,
              id,
              clock.instant()));
    } catch (RuntimeException e) {
      // Losing a usage record must not fail an analysis the user has already paid for in time.
      log.error("Could not record AI usage", e);
    }
  }

  private static Outcome outcomeOf(Failure failure) {
    return switch (failure) {
      case REFUSED -> Outcome.REFUSED;
      case INCOMPLETE -> Outcome.INCOMPLETE;
      case INVALID_OUTPUT -> Outcome.INVALID_OUTPUT;
      case TIMEOUT -> Outcome.TIMEOUT;
      case UNAVAILABLE, NOT_CONFIGURED -> Outcome.UNAVAILABLE;
    };
  }

  private static ApiException toApiException(Failure failure) {
    return switch (failure) {
      case NOT_CONFIGURED ->
          new ApiException(
              ErrorCode.ANALYSIS_UNAVAILABLE, "Scene analysis isn't set up on this server.");
      case UNAVAILABLE ->
          new ApiException(
              ErrorCode.ANALYSIS_UNAVAILABLE,
              "The analysis service is busy or unavailable. Try again shortly.",
              List.of(),
              30L);
      case TIMEOUT ->
          new ApiException(
              ErrorCode.ANALYSIS_TIMEOUT, "The analysis took too long. Try again shortly.");
      case REFUSED ->
          new ApiException(
              ErrorCode.ANALYSIS_REFUSED,
              "This frame couldn't be analysed. Try capturing a different view.");
      case INCOMPLETE, INVALID_OUTPUT ->
          new ApiException(
              ErrorCode.ANALYSIS_FAILED, "The analysis didn't produce a usable result. Try again.");
    };
  }
}
