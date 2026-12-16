package com.scenesense.ai;

import com.scenesense.analysis.SceneAnalysisException;
import com.scenesense.analysis.SceneAnalysisException.Failure;
import com.scenesense.analysis.SceneAnalysisProvider;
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
