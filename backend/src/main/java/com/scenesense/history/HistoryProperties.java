package com.scenesense.history;

import com.scenesense.security.RateLimitPolicy;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Limits on history (PHASE-7-PLAN H5, H8, H9).
 *
 * @param maxSavedPerAnalysis saved recommendations for one analysis
 * @param maxNoteLength characters in an analysis's note
 * @param maxFeedbackCommentLength characters in a feedback comment
 * @param pageSize analyses per history page unless the client asks for fewer or more
 * @param maxPageSize the most analyses one page can hold
 * @param writesPerUser saves, notes, stars and feedback per user per period; deletions are never
 *     limited
 */
@Validated
@ConfigurationProperties("scenesense.history")
public record HistoryProperties(
    @Min(1) @Max(500) int maxSavedPerAnalysis,
    @Min(1) @Max(10_000) int maxNoteLength,
    @Min(1) @Max(5_000) int maxFeedbackCommentLength,
    @Min(1) @Max(100) int pageSize,
    @Min(1) @Max(100) int maxPageSize,
    @Valid @NotNull RateLimitPolicy writesPerUser) {}
