package com.scenesense.ai;

import com.scenesense.knowledge.EmbeddingProvider;
import java.util.ArrayList;
import java.util.List;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/** Embeddings from OpenAI ({@code POST /v1/embeddings}), checked before they are used. */
public class OpenAiEmbeddingProvider implements EmbeddingProvider {

  private final OpenAiResponsesClient client;
  private final OpenAiResponsesClient queryClient;
  private final EmbeddingProperties properties;
  private final JsonMapper jsonMapper;

  public OpenAiEmbeddingProvider(
      OpenAiResponsesClient client,
      OpenAiResponsesClient queryClient,
      EmbeddingProperties properties,
      JsonMapper jsonMapper) {
    this.client = client;
    this.queryClient = queryClient;
    this.properties = properties;
    this.jsonMapper = jsonMapper;
  }

  @Override
  public boolean available() {
    return true;
  }

  @Override
  public Result embed(List<String> texts) {
    return embed(client, texts);
  }

  @Override
  public Result embedQuery(String text) {
    return embed(queryClient, List.of(text));
  }

  private Result embed(OpenAiResponsesClient client, List<String> texts) {
    if (texts.isEmpty()) {
      throw new IllegalArgumentException("Nothing to embed");
    }
    ObjectNode request = jsonMapper.createObjectNode();
    request.put("model", properties.model());
    request.put("encoding_format", "float");
    var input = request.putArray("input");
    texts.forEach(input::add);

    OpenAiResponsesClient.Response response;
    try {
      response = client.post("/v1/embeddings", request);
    } catch (OpenAiResponsesClient.OpenAiCallException e) {
      throw new EmbeddingException(e.getMessage(), e.attempts(), e);
    }

    JsonNode data = response.body().path("data");
    if (!data.isArray() || data.size() != texts.size()) {
      throw new EmbeddingException(
          "OpenAI returned %d embeddings for %d texts".formatted(data.size(), texts.size()),
          response.attempts(),
          null);
    }
    double[][] vectors = new double[texts.size()][];
    int dimensions = -1;
    for (JsonNode item : data) {
      int index = item.path("index").asInt(-1);
      JsonNode values = item.path("embedding");
      if (index < 0 || index >= vectors.length || vectors[index] != null || !values.isArray()) {
        throw new EmbeddingException(
            "OpenAI returned a malformed embedding", response.attempts(), null);
      }
      if (dimensions == -1) {
        dimensions = values.size();
      }
      if (values.size() == 0 || values.size() != dimensions) {
        throw new EmbeddingException(
            "OpenAI returned embeddings of different sizes", response.attempts(), null);
      }
      double[] vector = new double[values.size()];
      for (int i = 0; i < vector.length; i++) {
        vector[i] = values.get(i).asDouble();
      }
      vectors[index] = vector;
    }
    long tokens = response.body().path("usage").path("prompt_tokens").asLong(0);
    String model = response.body().path("model").asString(properties.model());
    return new Result(
        new ArrayList<>(List.of(vectors)),
        "openai",
        model,
        tokens,
        properties.estimate(tokens),
        response.latency(),
        response.attempts());
  }
}
