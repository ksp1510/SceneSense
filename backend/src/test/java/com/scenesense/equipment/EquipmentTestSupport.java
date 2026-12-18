package com.scenesense.equipment;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.jayway.jsonpath.JsonPath;
import com.scenesense.analysis.SceneAnalysis;
import com.scenesense.analysis.scene.SceneFacts;
import com.scenesense.support.AuthTestClient.Session;
import java.io.IOException;
import java.time.Instant;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.json.JsonMapper;

/** Requests and example bodies for the saved-equipment tests (catalogue fixture: test data). */
final class EquipmentTestSupport {

  static final String USER_LENS =
      """
      {"userEntered": {"name": "Old prime", "focalLengthMinimumMm": 50, "focalLengthMaximumMm": 50,
        "maximumApertureWide": 1.8, "maximumApertureTele": 1.8, "minimumAperture": 22}}
      """;

  static final String USER_CAMERA =
      """
      {"userEntered": {"name": "My body", "sensorFormat": "FULL_FRAME", "isoMinimum": 100,
        "isoMaximum": 51200, "slowestShutterSeconds": 30, "fastestShutterSeconds": 0.000125}}
      """;

  private final MockMvc mvc;

  EquipmentTestSupport(MockMvc mvc) {
    this.mvc = mvc;
  }

  static String catalogueCamera(String id) {
    return "{\"catalogueId\": \"" + id + "\"}";
  }

  static String catalogueLens(String id) {
    return "{\"catalogueId\": \"" + id + "\"}";
  }

  static String kit(String nickname, String camera, String... lenses) {
    return "{\"nickname\": \""
        + nickname
        + "\", \"camera\": "
        + camera
        + ", \"lenses\": ["
        + String.join(", ", lenses)
        + "]}";
  }

  ResultActions create(Session session, String body) throws Exception {
    return mvc.perform(
        post("/api/v1/equipment")
            .header(HttpHeaders.AUTHORIZATION, session.bearer())
            .contentType(MediaType.APPLICATION_JSON)
            .content(body));
  }

  String createId(Session session, String body) throws Exception {
    String json = create(session, body).andReturn().getResponse().getContentAsString();
    return JsonPath.read(json, "$.id");
  }

  ResultActions get(Session session, String path) throws Exception {
    return mvc.perform(
        org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(path)
            .header(HttpHeaders.AUTHORIZATION, session.bearer()));
  }

  ResultActions put(Session session, String path, String body) throws Exception {
    var request =
        org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(path)
            .header(HttpHeaders.AUTHORIZATION, session.bearer());
    if (body != null) {
      request = request.contentType(MediaType.APPLICATION_JSON).content(body);
    }
    return mvc.perform(request);
  }

  ResultActions delete(Session session, String path) throws Exception {
    return mvc.perform(
        org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete(path)
            .header(HttpHeaders.AUTHORIZATION, session.bearer()));
  }

  ResultActions recommend(Session session, String analysisId, String equipment) throws Exception {
    return mvc.perform(
        post("/api/v1/recommendations")
            .header(HttpHeaders.AUTHORIZATION, session.bearer())
            .contentType(MediaType.APPLICATION_JSON)
            .content(
                "{\"sceneAnalysisId\": \"" + analysisId + "\", \"equipment\": " + equipment + "}"));
  }

  static String storeAnalysis(MongoTemplate mongo, String userId) {
    return mongo
        .insert(
            new SceneAnalysis(
                null,
                userId,
                Instant.now(),
                facts(),
                null,
                new SceneAnalysis.ImageInfo("image/jpeg", 1024, 768, 50_000),
                "test",
                "test-model",
                "scene-analysis.v1",
                "scene-facts.v1",
                null,
                null,
                null,
                null))
        .id();
  }

  private static SceneFacts facts() {
    try (var in = new ClassPathResource("ai/valid-scene-facts.json").getInputStream()) {
      return JsonMapper.builder().build().readValue(in, SceneFacts.class);
    } catch (IOException e) {
      throw new IllegalStateException(e);
    }
  }
}
