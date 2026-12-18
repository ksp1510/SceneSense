package com.scenesense.analysis;

import com.scenesense.security.RateLimitPolicy;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;
import org.springframework.validation.annotation.Validated;

/**
 * Limits for scene-analysis requests. The web app sends JPEGs of at most 1536 px and 1.5 MB
 * (ADR-0006); the server limits are a little wider so a client-side change can't break uploads, but
 * small enough to bound cost and decoding work.
 *
 * @param maxImageSize largest accepted upload
 * @param maxLongEdge largest accepted width or height, in pixels
 * @param minShortEdge smallest accepted width or height, in pixels
 * @param maxContextLength longest optional scene description, in characters
 * @param perUser analyses allowed per user per period
 * @param thumbnailMaxSize largest thumbnail kept with the user's consent (PHASE-7-PLAN H4)
 * @param thumbnailMaxLongEdge largest thumbnail width or height, in pixels
 */
@Validated
@ConfigurationProperties("scenesense.analysis")
public record SceneAnalysisProperties(
    @NotNull DataSize maxImageSize,
    @Min(256) @Max(8192) int maxLongEdge,
    @Min(32) int minShortEdge,
    @Min(0) @Max(2000) int maxContextLength,
    @Valid @NotNull RateLimitPolicy perUser,
    @NotNull DataSize thumbnailMaxSize,
    @Min(64) @Max(1024) int thumbnailMaxLongEdge) {}
