package com.scenesense.security;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** Rate limits for the unauthenticated auth endpoints. */
@Validated
@ConfigurationProperties("scenesense.rate-limit")
public record RateLimitProperties(
    boolean enabled,
    @Valid @NotNull RateLimitPolicy loginPerIp,
    @Valid @NotNull RateLimitPolicy loginPerEmail,
    @Valid @NotNull RateLimitPolicy registerPerIp,
    @Valid @NotNull RateLimitPolicy refreshPerIp) {}
