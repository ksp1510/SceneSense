package com.scenesense.ai;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * OpenAI connection settings. The model identifier is configuration only (PROJECT-INSTRUCTIONS §7):
 * no model name appears in code.
 *
 * @param apiKey secret; from the environment or AWS Secrets Manager, never logged. Empty disables
 *     scene analysis (requests answer {@code ANALYSIS_UNAVAILABLE}).
 * @param model a vision model that supports Structured Outputs. Required when {@code apiKey} is
 *     set.
 * @param baseUrl the API root, without {@code /v1}. Overridable for tests.
 * @param maxRetries extra attempts after a retryable failure (429, 5xx, connection errors)
 * @param imageDetail the Responses API image detail level: {@code low}, {@code high} or {@code
 *     auto}
 * @param reasoningEffort sent as {@code reasoning.effort} when set; leave empty for models that do
 *     not reason
 * @param pricing optional, for cost estimates in usage records. Left empty, costs are not
 *     estimated; prices are never guessed.
 */
@Validated
@ConfigurationProperties("scenesense.ai.openai")
public record OpenAiProperties(
    String apiKey,
    String model,
    @NotNull URI baseUrl,
    @NotNull Duration connectTimeout,
    @NotNull Duration readTimeout,
    @Min(0) @Max(5) int maxRetries,
    @NotBlank @Pattern(regexp = "low|high|auto") String imageDetail,
    @Min(256) @Max(32_000) int maxOutputTokens,
    String reasoningEffort,
    @NotNull Pricing pricing) {

  /** USD per million tokens, from OpenAI's pricing page for the configured model. */
  public record Pricing(
      @DecimalMin("0") BigDecimal inputPerMillionUsd,
      @DecimalMin("0") BigDecimal outputPerMillionUsd) {

    public boolean configured() {
      return inputPerMillionUsd != null && outputPerMillionUsd != null;
    }

    /** The cost of a call in USD, or null when prices aren't configured. */
    public BigDecimal estimate(long inputTokens, long outputTokens) {
      if (!configured()) {
        return null;
      }
      BigDecimal million = BigDecimal.valueOf(1_000_000);
      return inputPerMillionUsd
          .multiply(BigDecimal.valueOf(inputTokens))
          .add(outputPerMillionUsd.multiply(BigDecimal.valueOf(outputTokens)))
          .divide(million, 6, RoundingMode.HALF_UP);
    }
  }

  public OpenAiProperties {
    apiKey = blankToNull(apiKey);
    model = blankToNull(model);
    reasoningEffort = blankToNull(reasoningEffort);
    if (pricing == null) {
      pricing = new Pricing(null, null);
    }
    if (apiKey != null && model == null) {
      throw new IllegalStateException("OPENAI_MODEL must be set when OPENAI_API_KEY is set");
    }
  }

  public boolean enabled() {
    return apiKey != null;
  }

  private static String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value.strip();
  }

  /** Never print the key, even partially. */
  @Override
  public String toString() {
    return "OpenAiProperties[model=%s, baseUrl=%s, apiKey=%s]"
        .formatted(model, baseUrl, apiKey == null ? "unset" : "set");
  }
}
