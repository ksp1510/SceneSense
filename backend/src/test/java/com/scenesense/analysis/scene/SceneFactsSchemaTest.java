package com.scenesense.analysis.scene;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.RecordComponent;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Keeps {@code scene-facts.v1.schema.json} and {@link SceneFacts} in step, and the schema within
 * the rules of OpenAI Structured Outputs strict mode: every object closes with {@code
 * additionalProperties: false} and lists every property as required.
 */
class SceneFactsSchemaTest {

  private final JsonNode schema = load();

  private static JsonNode load() {
    try (var in = new ClassPathResource(SceneFactsVersions.SCHEMA_RESOURCE).getInputStream()) {
      return JsonMapper.builder().build().readTree(in);
    } catch (IOException e) {
      throw new IllegalStateException(e);
    }
  }

  @Test
  void schemaMatchesTheRecordExactly() {
    List<String> mismatches = new ArrayList<>();
    compare(schema, SceneFacts.class, "$", mismatches);
    assertThat(mismatches).isEmpty();
  }

  @Test
  void everyObjectIsClosedAndFullyRequired() {
    List<String> problems = new ArrayList<>();
    checkStrict(schema, "$", problems);
    assertThat(problems).isEmpty();
  }

  @Test
  void schemaHasNoFieldForCameraSettings() {
    String text = schema.toString().toLowerCase();
    for (String forbidden :
        List.of("aperture", "shutter", "\"iso\"", "exposurevalue", "focallength", "fnumber")) {
      assertThat(text).as("ADR-0005: no %s in scene facts", forbidden).doesNotContain(forbidden);
    }
  }

  private static void checkStrict(JsonNode node, String path, List<String> problems) {
    if (node.has("properties")) {
      if (!node.path("additionalProperties").isBoolean()
          || node.path("additionalProperties").asBoolean()) {
        problems.add(path + ": additionalProperties must be false");
      }
      Set<String> properties = new HashSet<>(node.path("properties").propertyNames());
      Set<String> required = new HashSet<>();
      node.path("required").forEach(r -> required.add(r.asString()));
      if (!properties.equals(required)) {
        problems.add(path + ": required " + required + " != properties " + properties);
      }
      node.path("properties")
          .properties()
          .forEach(e -> checkStrict(e.getValue(), path + "." + e.getKey(), problems));
    }
    if (node.has("items")) {
      checkStrict(node.path("items"), path + "[]", problems);
    }
  }

  private static void compare(JsonNode node, Type type, String path, List<String> out) {
    Class<?> raw = rawClass(type);
    if (raw.isRecord()) {
      Set<String> fields = new HashSet<>();
      for (RecordComponent component : raw.getRecordComponents()) {
        fields.add(component.getName());
        JsonNode property = node.path("properties").path(component.getName());
        if (property.isMissingNode()) {
          out.add(path + "." + component.getName() + ": missing from schema");
        } else {
          compare(property, component.getGenericType(), path + "." + component.getName(), out);
        }
      }
      Set<String> schemaFields = new HashSet<>(node.path("properties").propertyNames());
      schemaFields.removeAll(fields);
      schemaFields.forEach(f -> out.add(path + "." + f + ": not in record"));
    } else if (raw.isEnum()) {
      Set<String> javaValues = new HashSet<>();
      Arrays.stream(raw.getEnumConstants()).forEach(c -> javaValues.add(((Enum<?>) c).name()));
      Set<String> schemaValues = new HashSet<>();
      node.path("enum").forEach(v -> schemaValues.add(v.asString()));
      if (!javaValues.equals(schemaValues)) {
        out.add(path + ": enum " + schemaValues + " != " + javaValues);
      }
    } else if (List.class.isAssignableFrom(raw)) {
      if (!"array".equals(node.path("type").asString(""))) {
        out.add(path + ": expected array");
      }
      Type element = ((ParameterizedType) type).getActualTypeArguments()[0];
      compare(node.path("items"), element, path + "[]", out);
    } else if (raw == String.class) {
      String expected = node.path("type").isArray() ? "nullable string" : "string";
      boolean ok =
          node.path("type").isArray()
              ? node.path("type").toString().contains("string")
              : "string".equals(node.path("type").asString(""));
      if (!ok) {
        out.add(path + ": expected " + expected);
      }
    } else if (raw == boolean.class) {
      if (!"boolean".equals(node.path("type").asString(""))) {
        out.add(path + ": expected boolean");
      }
    } else {
      out.add(path + ": unhandled type " + raw);
    }
  }

  private static Class<?> rawClass(Type type) {
    if (type instanceof Class<?> c) {
      return c;
    }
    if (type instanceof ParameterizedType p) {
      return (Class<?>) p.getRawType();
    }
    // Annotated type arguments such as List<@NotBlank String> still resolve to their class.
    return (Class<?>) ((java.lang.reflect.AnnotatedType) type).getType();
  }
}
