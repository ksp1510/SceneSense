package com.scenesense.ai;

import com.scenesense.analysis.SceneAnalysisException;
import com.scenesense.analysis.SceneAnalysisException.Failure;
import com.scenesense.analysis.SceneAnalysisProvider;
import com.scenesense.knowledge.AnswerProvider;
import com.scenesense.knowledge.EmbeddingProvider;
import jakarta.validation.Validator;
import java.net.http.HttpClient;
import java.time.Clock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

/**
 * Chooses the scene-analysis provider: OpenAI when an API key is configured, otherwise one that
 * answers every request with {@link Failure#NOT_CONFIGURED}, so the rest of the app still runs
 * without a key.
 */
@Configuration(proxyBeanMethods = false)
public class AiConfig {

  private static final Logger log = LoggerFactory.getLogger(AiConfig.class);

  @Bean
  SceneAnalysisProvider sceneAnalysisProvider(
      OpenAiProperties properties, JsonMapper jsonMapper, Validator validator, Clock clock) {
    if (!properties.enabled()) {
      log.warn("OPENAI_API_KEY is not set: scene analysis is disabled");
      return (image, context) -> {
        throw new SceneAnalysisException(
            Failure.NOT_CONFIGURED, "Scene analysis is not configured", null);
      };
    }
    log.info("Scene analysis uses OpenAI model {}", properties.model());
    return new OpenAiSceneAnalysisProvider(
        openAiClient(properties, jsonMapper, clock), properties, jsonMapper, validator);
  }

  /** OpenAI embeddings when a key is configured; otherwise search uses keywords only. */
  @Bean
  EmbeddingProvider embeddingProvider(
      OpenAiProperties properties,
      EmbeddingProperties embeddings,
      JsonMapper jsonMapper,
      Clock clock) {
    if (!properties.enabled()) {
      log.warn("OPENAI_API_KEY is not set: knowledge search uses keywords only");
      return EmbeddingProvider.UNAVAILABLE;
    }
    log.info("Knowledge embeddings use OpenAI model {}", embeddings.model());
    OpenAiProperties forQueries =
        new OpenAiProperties(
            properties.apiKey(),
            properties.model(),
            properties.baseUrl(),
            properties.connectTimeout(),
            embeddings.queryTimeout(),
            0,
            properties.imageDetail(),
            properties.maxOutputTokens(),
            properties.reasoningEffort(),
            properties.pricing());
    return new OpenAiEmbeddingProvider(
        openAiClient(properties, jsonMapper, clock),
        openAiClient(forQueries, jsonMapper, clock),
        embeddings,
        jsonMapper);
  }

  /** Ask SceneSense when a key is configured; otherwise the endpoint says it isn't set up. */
  @Bean
  AnswerProvider answerProvider(
      OpenAiProperties properties, AnswerProperties answers, JsonMapper jsonMapper, Clock clock) {
    if (!properties.enabled()) {
      log.warn("OPENAI_API_KEY is not set: Ask SceneSense is disabled");
      return AnswerProvider.NOT_CONFIGURED;
    }
    OpenAiProperties resolved = answers.resolve(properties);
    log.info("Ask SceneSense uses OpenAI model {}", resolved.model());
    return new OpenAiAnswerProvider(
        openAiClient(resolved, jsonMapper, clock), resolved, jsonMapper);
  }

  static OpenAiResponsesClient openAiClient(
      OpenAiProperties properties, JsonMapper jsonMapper, Clock clock) {
    return openAiClient(properties, jsonMapper, clock, duration -> Thread.sleep(duration));
  }

  /** As in production, with the pause between retries replaceable for tests. */
  static OpenAiResponsesClient openAiClient(
      OpenAiProperties properties,
      JsonMapper jsonMapper,
      Clock clock,
      OpenAiResponsesClient.Sleeper sleeper) {
    HttpClient http = HttpClient.newBuilder().connectTimeout(properties.connectTimeout()).build();
    JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(http);
    factory.setReadTimeout(properties.readTimeout());
    RestClient restClient =
        RestClient.builder()
            .baseUrl(properties.baseUrl().toString())
            .requestFactory(factory)
            .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + properties.apiKey())
            .build();
    return new OpenAiResponsesClient(
        restClient, jsonMapper, properties.maxRetries(), sleeper, clock);
  }
}
