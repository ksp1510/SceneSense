package com.scenesense.ai;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Ask SceneSense answers (PHASE-6-PLAN K8, step 6e). Uses the key and base URL of {@link
 * OpenAiProperties}. The model is configuration only.
 *
 * @param model a model that supports Structured Outputs. Left empty, the scene-analysis model is
 *     used with its reasoning effort and prices.
 * @param reasoningEffort for a separately configured model; ignored when {@code model} is empty
 * @param pricing for a separately configured model, never borrowed from another model; left empty,
 *     costs are not estimated
 * @param readTimeout how long a question waits for its answer
 * @param maxRetries extra attempts after a retryable failure
 * @param maxOutputTokens the answer's limit, reasoning included
 */
@Validated
@ConfigurationProperties("scenesense.ai.answers")
public record AnswerProperties(
    String model,
    String reasoningEffort,
    @Valid @NotNull OpenAiProperties.Pricing pricing,
    @NotNull Duration readTimeout,
    @Min(0) @Max(3) int maxRetries,
    @Min(256) @Max(16_000) int maxOutputTokens) {

  public AnswerProperties {
    model = model == null || model.isBlank() ? null : model.strip();
    reasoningEffort =
        reasoningEffort == null || reasoningEffort.isBlank() ? null : reasoningEffort.strip();
    if (pricing == null) {
      pricing = new OpenAiProperties.Pricing(null, null);
    }
  }

  /** The OpenAI settings answers are sent with. */
  OpenAiProperties resolve(OpenAiProperties openAi) {
    boolean own = model != null;
    return new OpenAiProperties(
        openAi.apiKey(),
        own ? model : openAi.model(),
        openAi.baseUrl(),
        openAi.connectTimeout(),
        readTimeout,
        maxRetries,
        openAi.imageDetail(),
        maxOutputTokens,
        own ? reasoningEffort : openAi.reasoningEffort(),
        own ? pricing : openAi.pricing());
  }
}
