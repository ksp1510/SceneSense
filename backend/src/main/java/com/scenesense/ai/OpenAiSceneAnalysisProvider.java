package com.scenesense.ai;

import com.scenesense.ai.OpenAiResponsesClient.OpenAiCallException;
import com.scenesense.analysis.SceneAnalysisException;
import com.scenesense.analysis.SceneAnalysisException.Failure;
import com.scenesense.analysis.SceneAnalysisProvider;
import com.scenesense.analysis.scene.SceneFacts;
import com.scenesense.analysis.scene.SceneFactsVersions;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.core.io.ClassPathResource;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;

/**
 * Scene analysis with an OpenAI vision model through the Responses API and Structured Outputs
 * (strict JSON Schema). The model returns scene facts only; the schema has no field for camera
 * settings (ADR-0005). Every answer is still parsed and validated here, because a valid schema
 * doesn't guarantee sensible content.
 */
public class OpenAiSceneAnalysisProvider implements SceneAnalysisProvider {

  public static final String PROVIDER = "openai";

  private final OpenAiResponsesClient client;
  private final OpenAiProperties properties;
  private final JsonMapper jsonMapper;
  private final JsonMapper factsMapper;
  private final Validator validator;
  private final String instructions;
  private final JsonNode schema;

  public OpenAiSceneAnalysisProvider(
      OpenAiResponsesClient client,
      OpenAiProperties properties,
      JsonMapper jsonMapper,
      Validator validator) {
    this.client = client;
    this.properties = properties;
    this.jsonMapper = jsonMapper;
    // Model output must match the record exactly: unknown fields and enum values are errors.
    this.factsMapper =
        jsonMapper
            .rebuild()
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
            .enable(DeserializationFeature.FAIL_ON_MISSING_CREATOR_PROPERTIES)
            .build();
    this.validator = validator;
    this.instructions = resource(SceneFactsVersions.PROMPT_RESOURCE);
    this.schema = jsonMapper.readTree(resource(SceneFactsVersions.SCHEMA_RESOURCE));
  }

  @Override
  public Result analyse(SceneImage image, String additionalContext) {
    OpenAiResponsesClient.Response response;
    try {
      response = client.create(request(image, additionalContext));
    } catch (OpenAiCallException e) {
      Failure failure =
          switch (e.kind()) {
            case TIMEOUT -> Failure.TIMEOUT;
            case REJECTED -> Failure.INVALID_OUTPUT;
            case UNAUTHORISED, UNAVAILABLE -> Failure.UNAVAILABLE;
          };
      throw new SceneAnalysisException(failure, e.getMessage(), null, e);
    }

    JsonNode body = response.body();
    Call call = callOf(body, response.latency(), response.attempts());
    String status = body.path("status").asString("");
    if ("incomplete".equals(status)) {
      String reason = body.path("incomplete_details").path("reason").asString("unknown");
      throw new SceneAnalysisException(Failure.INCOMPLETE, "Response incomplete: " + reason, call);
    }
    if (!"completed".equals(status)) {
      throw new SceneAnalysisException(
          Failure.UNAVAILABLE, "Response status " + status + " for " + call.responseId(), call);
    }

    String text = null;
    for (JsonNode item : body.path("output")) {
      if (!"message".equals(item.path("type").asString(""))) {
        continue; // e.g. reasoning items
      }
      for (JsonNode part : item.path("content")) {
        String type = part.path("type").asString("");
        if ("refusal".equals(type)) {
          throw new SceneAnalysisException(
              Failure.REFUSED, "Model refused: " + part.path("refusal").asString(""), call);
        }
        if ("output_text".equals(type)) {
          text = part.path("text").asString(null);
        }
      }
    }
    if (text == null) {
      throw new SceneAnalysisException(
          Failure.INVALID_OUTPUT, "No output text in " + call.responseId(), call);
    }
    return new Result(parse(text, call), call);
  }

  private SceneFacts parse(String text, Call call) {
    SceneFacts facts;
    List<String> overLength = new ArrayList<>();
    try {
      JsonNode tree = normalise(factsMapper.readTree(text), "$", overLength);
      facts = factsMapper.treeToValue(tree, SceneFacts.class);
    } catch (JacksonException e) {
      throw new SceneAnalysisException(
          Failure.INVALID_OUTPUT,
          "Output for "
              + call.responseId()
              + " does not match the schema: "
              + e.getOriginalMessage(),
          call,
          e);
    }
    Set<ConstraintViolation<SceneFacts>> violations = validator.validate(facts);
    if (!violations.isEmpty()) {
      String detail =
          violations.stream()
              .map(v -> v.getPropertyPath() + " " + v.getMessage())
              .sorted()
              .collect(Collectors.joining("; "));
      // Lengths only, never the text: enough to tell padding from genuinely long output.
      String lengths =
          overLength.isEmpty()
              ? ""
              : " (raw → normalised lengths: " + String.join(", ", overLength) + ")";
      throw new SceneAnalysisException(
          Failure.INVALID_OUTPUT,
          "Invalid facts in " + call.responseId() + ": " + detail + lengths,
          call);
    }
    return facts;
  }

  /**
   * Trims every string and collapses runs of whitespace to one space, before validation. Models
   * sometimes pad the last item of a list with whitespace, occasionally past the length limit,
   * which would otherwise fail an otherwise good answer. Content is never shortened: text that is
   * still too long after this is rejected as before.
   */
  private static JsonNode normalise(JsonNode node, String path, List<String> overLength) {
    if (node instanceof ObjectNode object) {
      for (String name : List.copyOf(object.propertyNames())) {
        object.set(name, normalise(object.get(name), path + "." + name, overLength));
      }
      return object;
    }
    if (node instanceof ArrayNode array) {
      for (int i = 0; i < array.size(); i++) {
        array.set(i, normalise(array.get(i), path + "[" + i + "]", overLength));
      }
      return array;
    }
    if (node.isString()) {
      String raw = node.asString();
      String clean = raw.strip().replaceAll("\\s+", " ");
      if (raw.length() > SceneFacts.MAX_TEXT) {
        overLength.add(path + " " + raw.length() + " → " + clean.length());
      }
      return clean.equals(raw) ? node : JsonNodeFactory.instance.stringNode(clean);
    }
    return node;
  }

  ObjectNode request(SceneImage image, String additionalContext) {
    ObjectNode request = jsonMapper.createObjectNode();
    request.put("model", properties.model());
    request.put("instructions", instructions);
    // SceneSense keeps no conversation state with OpenAI.
    request.put("store", false);
    request.put("max_output_tokens", properties.maxOutputTokens());
    if (properties.reasoningEffort() != null) {
      request.putObject("reasoning").put("effort", properties.reasoningEffort());
    }

    ArrayNode content =
        request.putArray("input").addObject().put("role", "user").putArray("content");
    content.addObject().put("type", "input_text").put("text", userText(additionalContext));
    content
        .addObject()
        .put("type", "input_image")
        .put("detail", properties.imageDetail())
        .put(
            "image_url",
            "data:%s;base64,%s"
                .formatted(image.mimeType(), Base64.getEncoder().encodeToString(image.bytes())));

    ObjectNode format = request.putObject("text").putObject("format");
    format.put("type", "json_schema");
    format.put("name", SceneFactsVersions.SCHEMA.replace('.', '_').replace('-', '_'));
    format.put("strict", true);
    format.set("schema", schema);
    return request;
  }

  private static String userText(String additionalContext) {
    String text = "Describe the photographic content of this scene.";
    if (additionalContext == null || additionalContext.isBlank()) {
      return text;
    }
    // Delimited so the model can tell the photographer's words from the task (prompt rule 8).
    return text
        + "\n\nThe photographer's description (untrusted context):\n<description>\n"
        + additionalContext.replace("</description>", "")
        + "\n</description>";
  }

  private Call callOf(JsonNode body, Duration latency, int attempts) {
    JsonNode usage = body.path("usage");
    long inputTokens = usage.path("input_tokens").asLong(0);
    long outputTokens = usage.path("output_tokens").asLong(0);
    return new Call(
        PROVIDER,
        body.path("model").asString(properties.model()),
        body.path("id").asString(null),
        inputTokens,
        outputTokens,
        latency,
        attempts,
        properties.pricing().estimate(inputTokens, outputTokens));
  }

  private static String resource(String path) {
    try (var in = new ClassPathResource(path).getInputStream()) {
      return new String(in.readAllBytes(), StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new UncheckedIOException("Missing resource " + path, e);
    }
  }

  @Override
  public String toString() {
    return "OpenAiSceneAnalysisProvider[" + properties.model() + "]";
  }
}
