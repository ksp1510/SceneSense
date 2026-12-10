package com.scenesense.security;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.Duration;

/** A token bucket: {@code capacity} requests, refilled in full every {@code period}. */
public record RateLimitPolicy(@Positive long capacity, @NotNull Duration period) {}
