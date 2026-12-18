package com.scenesense.analysis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.scenesense.analysis.AiUsageRecord.Outcome;
import com.scenesense.analysis.SceneAnalysisException.Failure;
import com.scenesense.analysis.SceneAnalysisProvider.Call;
import com.scenesense.analysis.scene.SceneFacts;
import com.scenesense.common.error.ApiException;
import com.scenesense.common.error.ErrorCode;
import com.scenesense.security.RateLimitPolicy;
import com.scenesense.security.RateLimiter;
import com.scenesense.users.UserService;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.util.unit.DataSize;

class SceneAnalysisServiceTest {

  private static final Instant NOW = Instant.parse("2026-12-16T10:00:00Z");
  private static final Call CALL =
      new Call(
          "openai",
          "test-model",
          "resp_1",
          1000,
          300,
          Duration.ofMillis(900),
          1,
          new BigDecimal("0.004"));

  private final SceneAnalysisProvider provider = mock(SceneAnalysisProvider.class);
  private final SceneAnalysisRepository analyses = mock(SceneAnalysisRepository.class);
  private final AiUsageRepository usage = mock(AiUsageRepository.class);
  private final UserService users = mock(UserService.class);
  private final RateLimiter rateLimiter = mock(RateLimiter.class);
  private final SceneAnalysisProperties properties =
      new SceneAnalysisProperties(
          DataSize.ofMegabytes(2),
          2048,
          256,
          20,
          new RateLimitPolicy(30, Duration.ofHours(1)),
          DataSize.ofKilobytes(40),
          320);
  private final SceneAnalysisService service =
      new SceneAnalysisService(
          provider,
          new ImageValidator(properties),
          analyses,
          usage,
          users,
          rateLimiter,
          properties,
          Clock.fixed(NOW, ZoneOffset.UTC));
  private final SceneFacts facts = mock(SceneFacts.class);
  private final MockMultipartFile image =
      new MockMultipartFile("image", "frame.jpg", "image/jpeg", TestImages.jpeg(640, 480));

  @BeforeEach
  void allowByDefault() {
    when(rateLimiter.tryAcquire(any(), anyString())).thenReturn(RateLimiter.Decision.allow());
    when(analyses.save(any()))
        .thenAnswer(invocation -> {
          SceneAnalysis a = invocation.getArgument(0);
          return new SceneAnalysis(
              "an_1",
              a.userId(),
              a.createdAt(),
              a.facts(),
              a.additionalContext(),
              a.image(),
              a.provider(),
              a.model(),
              a.promptVersion(),
              a.schemaVersion(),
              a.providerResponseId(),
              a.note(),
              a.thumbnail(),
              a.updatedAt());
        });
  }

  private AiUsageRecord recordedUsage() {
    ArgumentCaptor<AiUsageRecord> captor = ArgumentCaptor.forClass(AiUsageRecord.class);
    verify(usage).save(captor.capture());
    return captor.getValue();
  }

  @Test
  void storesTheAnalysisAndRecordsSuccessfulUsage() {
    when(provider.analyse(any(), eq("Beach at dusk")))
        .thenReturn(new SceneAnalysisProvider.Result(facts, CALL));

    SceneAnalysis saved = service.create("u1", image, "  Beach at dusk  ");

    assertThat(saved.id()).isEqualTo("an_1");
    assertThat(saved.userId()).isEqualTo("u1");
    assertThat(saved.createdAt()).isEqualTo(NOW);
    assertThat(saved.facts()).isSameAs(facts);
    assertThat(saved.additionalContext()).isEqualTo("Beach at dusk");
    assertThat(saved.image())
        .isEqualTo(new SceneAnalysis.ImageInfo("image/jpeg", 640, 480, image.getSize()));
    assertThat(saved.promptVersion()).isEqualTo("scene-analysis.v1");
    assertThat(saved.schemaVersion()).isEqualTo("scene-facts.v1");
    assertThat(saved.providerResponseId()).isEqualTo("resp_1");

    AiUsageRecord record = recordedUsage();
    assertThat(record.outcome()).isEqualTo(Outcome.SUCCESS);
    assertThat(record.userId()).isEqualTo("u1");
    assertThat(record.analysisId()).isEqualTo("an_1");
    assertThat(record.inputTokens()).isEqualTo(1000);
    assertThat(record.outputTokens()).isEqualTo(300);
    assertThat(record.estimatedCostUsd()).isEqualByComparingTo("0.004");
    assertThat(record.latencyMs()).isEqualTo(900);
  }

  @Test
  void aBlankDescriptionIsSentAsNull() {
    when(provider.analyse(any(), isNull()))
        .thenReturn(new SceneAnalysisProvider.Result(facts, CALL));
    assertThat(service.create("u1", image, "   ").additionalContext()).isNull();
  }

  @Test
  void aLongDescriptionIsRejectedBeforeAnyAiCall() {
    assertThatThrownBy(() -> service.create("u1", image, "x".repeat(21)))
        .isInstanceOfSatisfying(
            ApiException.class,
            e -> {
              assertThat(e.code()).isEqualTo(ErrorCode.VALIDATION_FAILED);
              assertThat(e.details().getFirst().field()).isEqualTo("additionalContext");
            });
    verifyNoInteractions(provider);
  }

  @Test
  void descriptionLengthCountsCharactersNotUtf16Units() {
    when(provider.analyse(any(), anyString()))
        .thenReturn(new SceneAnalysisProvider.Result(facts, CALL));
    // 20 emoji are 40 UTF-16 units but 20 characters: within the limit.
    service.create("u1", image, "📷".repeat(20));
  }

  @Test
  void anInvalidImageIsRejectedBeforeAnyAiCall() {
    var png = new MockMultipartFile("image", "frame.png", "image/png", TestImages.png(640, 480));
    assertThatThrownBy(() -> service.create("u1", png, null))
        .isInstanceOfSatisfying(
            ApiException.class,
            e -> assertThat(e.code()).isEqualTo(ErrorCode.UNSUPPORTED_MEDIA_TYPE));
    verifyNoInteractions(provider, usage);
  }

  @Test
  void rateLimitedRequestsAreRejectedWithRetryAfter() {
    when(rateLimiter.tryAcquire(eq(properties.perUser()), eq("analysis:user:u1")))
        .thenReturn(new RateLimiter.Decision(false, 120));
    assertThatThrownBy(() -> service.create("u1", image, null))
        .isInstanceOfSatisfying(
            ApiException.class,
            e -> {
              assertThat(e.code()).isEqualTo(ErrorCode.RATE_LIMITED);
              assertThat(e.retryAfterSeconds()).isEqualTo(120);
            });
    verifyNoInteractions(provider);
  }

  @Test
  void anInactiveUserIsRejected() {
    when(users.requireActive("u1")).thenThrow(new ApiException(ErrorCode.TOKEN_INVALID, "gone"));
    assertThatThrownBy(() -> service.create("u1", image, null)).isInstanceOf(ApiException.class);
    verifyNoInteractions(provider, rateLimiter);
  }

  @Test
  void anUnconfiguredProviderRecordsNoUsage() {
    when(provider.analyse(any(), any()))
        .thenThrow(new SceneAnalysisException(Failure.NOT_CONFIGURED, "no key", null));
    assertThatThrownBy(() -> service.create("u1", image, null))
        .isInstanceOfSatisfying(
            ApiException.class,
            e -> assertThat(e.code()).isEqualTo(ErrorCode.ANALYSIS_UNAVAILABLE));
    verify(usage, never()).save(any());
    verify(analyses, never()).save(any());
  }

  @ParameterizedTest
  @CsvSource({
    "REFUSED,REFUSED,ANALYSIS_REFUSED",
    "INCOMPLETE,INCOMPLETE,ANALYSIS_FAILED",
    "INVALID_OUTPUT,INVALID_OUTPUT,ANALYSIS_FAILED",
    "TIMEOUT,TIMEOUT,ANALYSIS_TIMEOUT",
    "UNAVAILABLE,UNAVAILABLE,ANALYSIS_UNAVAILABLE"
  })
  void failuresAreRecordedAndMappedToErrorCodes(Failure failure, Outcome outcome, ErrorCode code) {
    when(provider.analyse(any(), any()))
        .thenThrow(new SceneAnalysisException(failure, "internal detail", CALL));

    assertThatThrownBy(() -> service.create("u1", image, null))
        .isInstanceOfSatisfying(
            ApiException.class,
            e -> {
              assertThat(e.code()).isEqualTo(code);
              assertThat(e.getMessage()).doesNotContain("internal detail");
            });

    AiUsageRecord record = recordedUsage();
    assertThat(record.outcome()).isEqualTo(outcome);
    assertThat(record.inputTokens()).isEqualTo(1000);
    assertThat(record.analysisId()).isNull();
    verify(analyses, never()).save(any());
  }

  @Test
  void aFailureWithoutAnAnswerRecordsZeroTokens() {
    when(provider.analyse(any(), any()))
        .thenThrow(new SceneAnalysisException(Failure.TIMEOUT, "slow", null));
    assertThatThrownBy(() -> service.create("u1", image, null)).isInstanceOf(ApiException.class);
    AiUsageRecord record = recordedUsage();
    assertThat(record.provider()).isNull();
    assertThat(record.inputTokens()).isZero();
    assertThat(record.attempts()).isZero();
  }

  @Test
  void unavailableTellsTheClientWhenToRetry() {
    when(provider.analyse(any(), any()))
        .thenThrow(new SceneAnalysisException(Failure.UNAVAILABLE, "503", null));
    assertThatThrownBy(() -> service.create("u1", image, null))
        .isInstanceOfSatisfying(
            ApiException.class, e -> assertThat(e.retryAfterSeconds()).isEqualTo(30));
  }

  @Test
  void losingTheUsageRecordDoesNotFailTheAnalysis() {
    when(provider.analyse(any(), any())).thenReturn(new SceneAnalysisProvider.Result(facts, CALL));
    when(usage.save(any())).thenThrow(new RuntimeException("database hiccup"));
    assertThat(service.create("u1", image, null).id()).isEqualTo("an_1");
  }

  @Test
  void getLooksUpByOwner() {
    when(analyses.findByIdAndUserId("an_1", "u2")).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.get("u2", "an_1"))
        .isInstanceOfSatisfying(
            ApiException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.RESOURCE_NOT_FOUND));
  }
}
