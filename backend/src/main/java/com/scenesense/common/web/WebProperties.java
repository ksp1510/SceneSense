package com.scenesense.common.web;

import jakarta.validation.constraints.NotNull;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;
import org.springframework.validation.annotation.Validated;

/**
 * HTTP-level settings.
 *
 * @param maxJsonBodySize maximum size of a non-multipart request body
 * @param corsAllowedOrigins origins allowed to call the API cross-origin. Empty by default: the
 *     frontend and API share one origin (ADR-0002).
 * @param hstsEnabled send Strict-Transport-Security. Enabled in production only.
 */
@Validated
@ConfigurationProperties("scenesense.web")
public record WebProperties(
    @NotNull DataSize maxJsonBodySize, List<String> corsAllowedOrigins, boolean hstsEnabled) {

  public WebProperties {
    corsAllowedOrigins =
        corsAllowedOrigins == null
            ? List.of()
            : corsAllowedOrigins.stream().filter(o -> !o.isBlank()).toList();
  }
}
