package com.scenesense.equipment;

import com.scenesense.security.RateLimitPolicy;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Limits on saved equipment (PHASE-4-PLAN §14.1 S2).
 *
 * @param maxKitsPerUser kits one user can save
 * @param maxLensesPerKit lenses in one kit
 * @param writesPerUser saves, changes and deletions allowed per user per period
 */
@Validated
@ConfigurationProperties("scenesense.equipment")
public record EquipmentProperties(
    @Min(1) @Max(100) int maxKitsPerUser,
    @Min(1) @Max(50) int maxLensesPerKit,
    @Valid @NotNull RateLimitPolicy writesPerUser) {}
