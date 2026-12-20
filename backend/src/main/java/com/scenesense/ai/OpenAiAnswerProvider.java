package com.scenesense.ai;

import com.scenesense.ai.OpenAiResponsesClient.OpenAiCallException;
import com.scenesense.analysis.SceneAnalysisProvider.Call;
import com.scenesense.knowledge.AnswerProvider;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.springframework.core.io.ClassPathResource;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Ask SceneSense through the Responses API with a strict JSON Schema (PHASE-6-PLAN K8). The model
 * sees only the question and the numbered passages; every answer is checked here against the
 * schema's limits, because a valid schema doesn't guarantee sensible content.
 */
public class OpenAiAnswerProvider implements AnswerProvider {

  public static final String PROVIDER = "openai";
  public static final String PROMPT = "knowledge-answer.v1";
  static final String PROMPT_RESOURCE = "ai/knowledge-answer.v1.md";
  static final String SCHEMA_RESOURCE = "ai/knowledge-answer.v1.schema.json";

  private final OpenAiResponsesClient client;
  private final OpenAiProperties properties;
  private final JsonMapper jsonMapper;
  private final String instructions;
  private final JsonNode schema;

  public OpenAiAnswerProvider(
      OpenAiResponsesClient client, OpenAiProperties properties, JsonMapper jsonMapper) {
    this.client = client;
    this.properties = properties;
    this.jsonMapper = jsonMapper;
    this.instructions = resource(PROMPT_RESOURCE);
    this.schema = jsonMapper.readTree(resource(SCHEMA_RESOURCE));
  }

  @Override
  public Result answer(String question, List<Passage> passages) {
    if (passages.isEmpty() || passages.size() > MAX_PASSAGES) {
      throw new IllegalArgumentException("1 to " + MAX_PASSAGES + " passages");
    }
    OpenAiResponsesClient.Response response;
    try {
      response = client.create(request(question, passages));
    } catch (OpenAiCallException e) {
      Failure failure =
          switch (e.kind()) {
            case TIMEOUT -> Failure.TIMEOUT;
            case REJECTED -> Failure.INVALID_OUTPUT;
            case UNAUTHORISED, UNAVAILABLE -> Failure.UNAVAILABLE;
          };
      throw new AnswerException(failure, e.getMessage(), null, e);
    }

    JsonNode body = response.body();
    Call call = callOf(body, response.latency(), response.attempts());
    String status = body.path("status").asString("");
    if ("incomplete".equals(status)) {
      String reason = body.path("incomplete_details").path("reason").asString("unknown");
      throw new AnswerException(Failure.INCOMPLETE, "Response incomplete: " + reason, call);
    }
    if (!"completed".equals(status)) {
      throw new AnswerException(
          Failure.UNAVAILABLE, "Response status " + status + " for " + call.responseId(), call);
    }
    String text = null;
    for (JsonNode item : body.path("output")) {
      if (!"message".equals(item.path("type").asString(""))) {
        continue;
      }
      for (JsonNode part : item.path("content")) {
        String type = part.path("type").asString("");
        if ("refusal".equals(type)) {
          throw new AnswerException(Failure.REFUSED, "Model refused", call);
        }
        if ("output_text".equals(type)) {
          text = part.path("text").asString(null);
        }
      }
    }
    if (text == null) {
      throw new AnswerException(
          Failure.INVALID_OUTPUT, "No output text in " + call.responseId(), call);
    }
    return parse(text, passages.size(), call);
  }

  private Result parse(String text, int passageCount, Call call) {
    JsonNode tree;
    try {
      tree = jsonMapper.readTree(text);
    } catch (JacksonException e) {
      throw invalid(call, "output is not JSON");
    }
    if (!(tree instanceof ObjectNode root)
        || root.size() != 2
        || !root.path("status").isString()
        || !root.path("paragraphs").isArray()) {
      throw invalid(call, "output does not match the schema");
    }
    Status status;
    try {
      status = Status.valueOf(root.path("status").asString());
    } catch (IllegalArgumentException e) {
      throw invalid(call, "unknown status");
    }
    JsonNode items = root.path("paragraphs");
    if (items.size() > MAX_PARAGRAPHS) {
      throw invalid(call, items.size() + " paragraphs");
    }
    List<Paragraph> paragraphs = new ArrayList<>();
    for (int i = 0; i < items.size(); i++) {
      JsonNode item = items.get(i);
      if (!(item instanceof ObjectNode object)
          || object.size() != 2
          || !object.path("text").isString()
          || !object.path("citations").isArray()) {
        throw invalid(call, "paragraph " + i + " does not match the schema");
      }
      String clean = object.path("text").asString().strip().replaceAll("\\s+", " ");
      if (clean.isEmpty() || clean.length() > MAX_PARAGRAPH_LENGTH) {
        // Lengths only, never the text.
        throw invalid(call, "paragraph " + i + " has " + clean.length() + " characters");
      }
      JsonNode citations = object.path("citations");
      if (citations.size() > MAX_CITATIONS) {
        throw invalid(call, "paragraph " + i + " cites " + citations.size() + " passages");
      }
      Set<Integer> numbers = new LinkedHashSet<>();
      for (JsonNode citation : citations) {
        String label = citation.asString("");
        if (!label.matches("P[1-9]")) {
          throw invalid(call, "paragraph " + i + " cites an unknown label");
        }
        int number = Integer.parseInt(label.substring(1));
        // A label past the passages sent can't support anything; the service drops what's left.
        if (number <= passageCount) {
          numbers.add(number);
        }
      }
      paragraphs.add(new Paragraph(clean, List.copyOf(numbers)));
    }
    return new Result(status, paragraphs, call);
  }

  private static AnswerException invalid(Call call, String detail) {
    return new AnswerException(
        Failure.INVALID_OUTPUT, "Invalid answer in " + call.responseId() + ": " + detail, call);
  }

  ObjectNode request(String question, List<Passage> passages) {
    ObjectNode request = jsonMapper.createObjectNode();
    request.put("model", properties.model());
    request.put("instructions", instructions);
    request.put("store", false);
    request.put("max_output_tokens", properties.maxOutputTokens());
    if (properties.reasoningEffort() != null) {
      request.putObject("reasoning").put("effort", properties.reasoningEffort());
    }
    ArrayNode content =
        request.putArray("input").addObject().put("role", "user").putArray("content");
    content.addObject().put("type", "input_text").put("text", userText(question, passages));
    ObjectNode format = request.putObject("text").putObject("format");
    format.put("type", "json_schema");
    format.put("name", PROMPT.replace('.', '_').replace('-', '_'));
    format.put("strict", true);
    format.set("schema", schema);
    return request;
  }

  /** Passages and the question, each delimited so neither can close the other's tag. */
  static String userText(String question, List<Passage> passages) {
    StringBuilder text = new StringBuilder("Passages from the SceneSense guides:\n");
    for (int i = 0; i < passages.size(); i++) {
      Passage p = passages.get(i);
      text.append("\n<passage id=\"P")
          .append(i + 1)
          .append("\" guide=\"")
          .append(attribute(p.guideTitle()))
          .append("\" section=\"")
          .append(attribute(p.heading()))
          .append("\">\n")
          .append(p.text().replace("</passage>", ""))
          .append("\n</passage>\n");
    }
    return text.append("\nThe photographer's question (untrusted):\n<question>\n")
        .append(question.replace("</question>", ""))
        .append("\n</question>")
        .toString();
  }

  private static String attribute(String value) {
    return value.replace("\"", "'").replace("<", "").replace(">", "");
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
    return "OpenAiAnswerProvider[" + properties.model() + "]";
  }
}
