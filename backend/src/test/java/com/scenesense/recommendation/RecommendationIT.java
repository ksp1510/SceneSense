package com.scenesense.recommendation;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.scenesense.analysis.SceneAnalysis;
import com.scenesense.analysis.scene.SceneFacts;
import com.scenesense.support.AuthTestClient;
import com.scenesense.support.AuthTestClient.Session;
import com.scenesense.support.IntegrationTest;
import java.io.IOException;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.json.JsonMapper;

/** Recommendations end to end: stored scene facts, the real engine, the web layer. */
class RecommendationIT extends IntegrationTest {

  private static final String USER_GEAR =
      """
      "camera": {"name": "My body", "sensorFormat": "FULL_FRAME", "isoMinimum": 100,
                 "isoMaximum": 51200, "slowestShutterSeconds": 30,
                 "fastestShutterSeconds": 0.000125,
                 "stabilisation": {"presence": "YES", "ratedStops": 5},
                 "faceEyeDetection": true, "spotMetering": true},
      "lens": {"focalLengthMinimumMm": 24, "focalLengthMaximumMm": 70,
               "maximumApertureWide": 2.8, "maximumApertureTele": 2.8, "minimumAperture": 22}
      """;

  private Session session;
  private String analysisId;

  @BeforeEach
  void setUp() throws Exception {
    session = AuthTestClient.registerAndLogin(mvc, "photographer@example.com");
    analysisId = storeAnalysis(session.userId());
  }

  private String storeAnalysis(String userId) {
    SceneAnalysis saved =
        mongo.insert(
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
                null));
    return saved.id();
  }

  private static SceneFacts facts() {
    try (var in = new ClassPathResource("ai/valid-scene-facts.json").getInputStream()) {
      return JsonMapper.builder().build().readValue(in, SceneFacts.class);
    } catch (IOException e) {
      throw new IllegalStateException(e);
    }
  }

  private ResultActions recommend(String body) throws Exception {
    return mvc.perform(
        post("/api/v1/recommendations")
            .header(HttpHeaders.AUTHORIZATION, session.bearer())
            .contentType(MediaType.APPLICATION_JSON)
            .content(body));
  }

  private String body(String extra) {
    return "{\"sceneAnalysisId\": \"" + analysisId + "\", " + extra + "}";
  }

  @Test
  void aGenericProfileGivesSettingsMarkedAsGeneric() throws Exception {
    recommend(body("\"equipment\": {\"genericProfileId\": \"aps-c-kit-zoom\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.sceneAnalysisId").value(analysisId))
        .andExpect(jsonPath("$.intent").value("BALANCED"))
        .andExpect(jsonPath("$.engineVersion").value("photography-engine.v1"))
        .andExpect(jsonPath("$.equipment.genericProfileId").value("aps-c-kit-zoom"))
        .andExpect(jsonPath("$.equipment.cameraSource").value("GENERIC"))
        .andExpect(jsonPath("$.equipment.lensSource").value("GENERIC"))
        .andExpect(jsonPath("$.settings", hasSize(9)))
        // Without a meter reading, no shutter speed number (ADR-0005).
        .andExpect(
            jsonPath("$.settings[?(@.setting == 'SHUTTER_SPEED')].status")
                .value(contains("REQUIRES_METERING")))
        .andExpect(
            jsonPath("$.settings[?(@.setting == 'SHUTTER_SPEED')].value", contains(nullValue())))
        .andExpect(jsonPath("$.shutterFloor.display", notNullValue()))
        .andExpect(jsonPath("$.meteredExposure").value(nullValue()))
        // Generic values never read as verified specifications.
        .andExpect(
            jsonPath(
                "$.settings[?(@.setting == 'APERTURE')].evidence[*]", hasItem("GENERIC_PROFILE")))
        // A generic profile keeps the neutral terms (PHASE-4-PLAN §15, N5).
        .andExpect(
            jsonPath("$.settings[?(@.setting == 'SHOOTING_MODE')].manufacturerTerm")
                .value(contains(nullValue())))
        .andExpect(jsonPath("$.settings[*].evidence[*]", everyItem(not("EQUIPMENT_SPEC"))))
        .andExpect(jsonPath("$.assumptions[*].code", hasItem("GENERIC_EQUIPMENT")))
        // Learn more links from the (mock) test guides' tags (PHASE-6-PLAN K9).
        .andExpect(
            jsonPath("$.settings[?(@.setting == 'APERTURE')].learnMore[0].anchor")
                .value(contains("what-aperture-changes")))
        .andExpect(
            jsonPath("$.settings[?(@.setting == 'APERTURE')].learnMore[0].guideTitle")
                .value(contains("Aperture (test guide)")))
        .andExpect(
            jsonPath("$.settings[?(@.setting == 'SHUTTER_SPEED')].learnMore[0].status")
                .value(contains("DRAFT")))
        .andExpect(jsonPath("$.settings[?(@.setting == 'ISO')].learnMore[*]", hasSize(0)));
  }

  @Test
  void theUsersOwnGearWithAMeterReadingGivesExactSettings() throws Exception {
    recommend(
            body(
                "\"intent\": \"MAXIMUM_SHARPNESS\", \"focalLengthMm\": 35,"
                    + " \"meterReading\": {\"aperture\": 8, \"shutterSeconds\": 0.004, \"iso\": 100},"
                    + " \"equipment\": {"
                    + USER_GEAR
                    + "}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.intent").value("MAXIMUM_SHARPNESS"))
        .andExpect(jsonPath("$.equipment.cameraName").value("My body"))
        .andExpect(jsonPath("$.equipment.cameraSource").value("USER_INPUT"))
        .andExpect(jsonPath("$.equipment.lensName").value("Your lens"))
        .andExpect(jsonPath("$.equipment.focalLengthMm").value(35.0))
        .andExpect(
            jsonPath("$.settings[?(@.setting == 'SHUTTER_SPEED')].status").value(contains("FIXED")))
        .andExpect(
            jsonPath("$.settings[?(@.setting == 'SHUTTER_SPEED')].value", contains(notNullValue())))
        .andExpect(
            jsonPath(
                "$.settings[?(@.setting == 'SHUTTER_SPEED')].evidence[*]",
                hasItem("USER_METER_READING")))
        .andExpect(
            jsonPath("$.settings[?(@.setting == 'APERTURE')].evidence[*]", hasItem("USER_INPUT")))
        .andExpect(jsonPath("$.settings[*].evidence[*]", everyItem(not("GENERIC_PROFILE"))))
        .andExpect(jsonPath("$.meteredExposure.ev100").value(14.0));
  }

  @Test
  void anotherUsersAnalysisIsNotFound() throws Exception {
    Session other = AuthTestClient.registerAndLogin(mvc, "someone-else@example.com");
    String theirs = storeAnalysis(other.userId());
    recommend(
            "{\"sceneAnalysisId\": \""
                + theirs
                + "\", \"equipment\": {\"genericProfileId\": \"aps-c-kit-zoom\"}}")
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));
  }

  @Test
  void invalidRequestsGetFieldErrors() throws Exception {
    recommend(body("\"intent\": \"BALANCED\""))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
        .andExpect(jsonPath("$.details[*].field", hasItem("equipment")));

    recommend(body("\"equipment\": {\"genericProfileId\": \"aps-c-kit-zoom\", " + USER_GEAR + "}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.details[*].field", hasItem("equipment.oneSource")));

    recommend(body("\"equipment\": {\"genericProfileId\": \"no-such-profile\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.details[*].field", hasItem("equipment.genericProfileId")));

    recommend(
            body(
                "\"equipment\": {"
                    + USER_GEAR.replace("\"isoMaximum\": 51200", "\"isoMaximum\": 50")
                    + "}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.details[*].field", hasItem("equipment.camera.isoMaximum")));

    recommend(
            body(
                "\"focalLengthMm\": 200, \"equipment\": {\"genericProfileId\": \"aps-c-kit-zoom\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.details[*].field", hasItem("focalLengthMm")));

    recommend(body("\"intent\": \"NOT_AN_INTENT\", \"equipment\": {\"genericProfileId\": \"x\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
  }

  @Test
  void requiresSignIn() throws Exception {
    mvc.perform(
            post("/api/v1/recommendations")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body("\"equipment\": {\"genericProfileId\": \"aps-c-kit-zoom\"}")))
        .andExpect(status().isUnauthorized());
    mvc.perform(get("/api/v1/intents")).andExpect(status().isUnauthorized());
  }

  @Test
  void listsTheConfiguredIntentsAndGenericProfiles() throws Exception {
    mvc.perform(get("/api/v1/intents").header(HttpHeaders.AUTHORIZATION, session.bearer()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$", hasSize(9)))
        .andExpect(jsonPath("$[0].id").value("BALANCED"))
        .andExpect(jsonPath("$[0].isDefault").value(true))
        .andExpect(jsonPath("$[1].id").value("BOKEH"))
        .andExpect(jsonPath("$[8].id").value("WILDLIFE"));

    mvc.perform(
            get("/api/v1/equipment/generic-profiles")
                .header(HttpHeaders.AUTHORIZATION, session.bearer()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$", hasSize(6)))
        .andExpect(jsonPath("$[*].id", hasItem("aps-c-kit-zoom")))
        .andExpect(jsonPath("$[0].camera.isoMinimum").value(200.0))
        .andExpect(jsonPath("$[0].lens.focalLengthMinimumMm").value(24.0));
  }
}
