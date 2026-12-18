package com.scenesense.catalogue;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * The camera and lens catalogue's settings (PHASE-4-PLAN D3, D4).
 *
 * @param index classpath resource listing the catalogue's files
 * @param showUnverified offer entries nobody has checked yet; for local review, refused in prod
 */
@Validated
@ConfigurationProperties("scenesense.catalogue")
public record CatalogueProperties(@NotBlank String index, boolean showUnverified) {}
