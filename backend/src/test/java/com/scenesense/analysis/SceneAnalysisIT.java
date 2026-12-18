package com.scenesense.analysis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.scenesense.analysis.AiUsageRecord.Outcome;
import com.scenesense.analysis.SceneAnalysisException.Failure;
import com.scenesense.analysis.SceneAnalysisProvider.Call;
import com.scenesense.analysis.scene.SceneFacts;
import com.scenesense.support.AuthTestClient;
import com.scenesense.support.AuthTestClient.Session;
import com.scenesense.support.IntegrationTest;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.json.JsonMapper;

/** The scene-analysis API end to end, with the AI provider replaced: tests never call OpenAI. */
class SceneAnalysisIT extends IntegrationTest {

  private static final Call CALL =
      new Call(
          "openai",
          "test-model-2026",
          "resp_secret",
          1200,
          400,
          Duration.ofMillis(800),
          1,
          new BigDecimal("0.0056"));

  @MockitoBean SceneAnalysisProvider provider;

  private Session session;

  static SceneFacts validFacts() {
    try (var in = new ClassPathResource("ai/valid-scene-facts.json").getInputStream()) {
      return JsonMapper.builder().build().readValue(in, SceneFacts.class);
    } catch (IOException e) {
      throw new IllegalStateException(e);
    }
  }

  static MockMultipartFile jpeg() {
    return new MockMultipartFile("image", "frame.jpg", "image/jpeg", TestImages.jpeg(1024, 768));
  }

  @BeforeEach
  void signIn() throws Exception {
    session = AuthTestClient.registerAndLogin(mvc, "photographer@example.com");
  }

  @Test
  void analysesAFrameAndReturnsTheStoredResult() throws Exception {
    when(provider.analyse(any(), eq("Kids playing football")))
        .thenReturn(new SceneAnalysisProvider.Result(validFacts(), CALL));

    var response =
        mvc.perform(
                multipart("/api/v1/scene-analyses")
                    .file(jpeg())
                    .param("additionalContext", "Kids playing football")
                    .header(HttpHeaders.AUTHORIZATION, session.bearer()))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.id").isNotEmpty())
            .andExpect(jsonPath("$.schemaVersion").value("scene-facts.v1"))
            .andExpect(jsonPath("$.facts.sceneCategory").value("LANDSCAPE"))
            .andExpect(jsonPath("$.facts.lighting.apparentBrightness").value("BRIGHT"))
            .andExpect(jsonPath("$.facts.uncertainties[0]").isNotEmpty())
            .andExpect(jsonPath("$.additionalContext").value("Kids playing football"))
            .andExpect(jsonPath("$.image.width").value(1024))
            .andExpect(jsonPath("$.image.height").value(768))
            // Provider internals stay on the server.
            .andExpect(jsonPath("$.model").doesNotExist())
            .andExpect(jsonPath("$.providerResponseId").doesNotExist())
            .andExpect(jsonPath("$.userId").doesNotExist())
            .andReturn()
            .getResponse();

    String id = JsonPath.read(response.getContentAsString(), "$.id");
    assertThat(response.getHeader(HttpHeaders.LOCATION)).isEqualTo("/api/v1/scene-analyses/" + id);

    mvc.perform(
            get("/api/v1/scene-analyses/" + id).header(HttpHeaders.AUTHORIZATION, session.bearer()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(id))
        .andExpect(jsonPath("$.facts.primarySubject.kind").value("LANDSCAPE_FEATURE"))
        .andExpect(jsonPath("$.createdAt").isNotEmpty());

    SceneAnalysis stored = mongo.findById(id, SceneAnalysis.class);
    assertThat(stored.userId()).isEqualTo(session.userId());
    assertThat(stored.model()).isEqualTo("test-model-2026");
    assertThat(stored.promptVersion()).isEqualTo("scene-analysis.v1");
    assertThat(stored.image().bytes()).isPositive();

    var usage = mongo.findAll(AiUsageRecord.class);
    assertThat(usage)
        .singleElement()
        .satisfies(record -> {
          assertThat(record.outcome()).isEqualTo(Outcome.SUCCESS);
          assertThat(record.analysisId()).isEqualTo(id);
          assertThat(record.userId()).isEqualTo(session.userId());
          assertThat(record.estimatedCostUsd()).isEqualByComparingTo("0.0056");
        });
  }

  static MockMultipartFile thumbnail(byte[] bytes) {
    return new MockMultipartFile("thumbnail", "thumb.jpg", "image/jpeg", bytes);
  }

  @Test
  void keepsAThumbnailOnlyWithConsent() throws Exception {
    when(provider.analyse(any(), any()))
        .thenReturn(new SceneAnalysisProvider.Result(validFacts(), CALL));
    byte[] thumb = TestImages.jpeg(320, 240);

    String body =
        mvc.perform(
                multipart("/api/v1/scene-analyses")
                    .file(jpeg())
                    .file(thumbnail(thumb))
                    .param("keepThumbnail", "true")
                    .header(HttpHeaders.AUTHORIZATION, session.bearer()))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.hasThumbnail").value(true))
            .andExpect(jsonPath("$.savedRecommendations").isEmpty())
            .andReturn()
            .getResponse()
            .getContentAsString();
    SceneAnalysis stored = mongo.findById(JsonPath.read(body, "$.id"), SceneAnalysis.class);
    assertThat(stored.thumbnail().data()).isEqualTo(thumb);
    assertThat(stored.thumbnail().width()).isEqualTo(320);

    // Without consent nothing is kept: no thumbnail field, and the frame is never stored.
    String plain =
        mvc.perform(
                multipart("/api/v1/scene-analyses")
                    .file(jpeg())
                    .header(HttpHeaders.AUTHORIZATION, session.bearer()))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.hasThumbnail").value(false))
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(mongo.findById(JsonPath.read(plain, "$.id"), SceneAnalysis.class).thumbnail())
        .isNull();
  }

  @Test
  void refusesABadOrUnconsentedThumbnailBeforeCallingTheModel() throws Exception {
    // Sent without consent.
    mvc.perform(
            multipart("/api/v1/scene-analyses")
                .file(jpeg())
                .file(thumbnail(TestImages.jpeg(320, 240)))
                .header(HttpHeaders.AUTHORIZATION, session.bearer()))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.details[0].field").value("thumbnail"));
    // Consent without a thumbnail.
    mvc.perform(
            multipart("/api/v1/scene-analyses")
                .file(jpeg())
                .param("keepThumbnail", "true")
                .header(HttpHeaders.AUTHORIZATION, session.bearer()))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.details[0].field").value("thumbnail"));
    // Bigger than a thumbnail.
    mvc.perform(
            multipart("/api/v1/scene-analyses")
                .file(jpeg())
                .file(thumbnail(TestImages.jpeg(640, 480)))
                .param("keepThumbnail", "true")
                .header(HttpHeaders.AUTHORIZATION, session.bearer()))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.details[0].field").value("thumbnail"));
    // Not a JPEG.
    mvc.perform(
            multipart("/api/v1/scene-analyses")
                .file(jpeg())
                .file(thumbnail(TestImages.png(320, 240)))
                .param("keepThumbnail", "true")
                .header(HttpHeaders.AUTHORIZATION, session.bearer()))
        .andExpect(status().isUnsupportedMediaType());
    verifyNoInteractions(provider);
    assertThat(mongo.findAll(SceneAnalysis.class)).isEmpty();
  }

  @Test
  void anotherUsersAnalysisIsNotFound() throws Exception {
    when(provider.analyse(any(), any()))
        .thenReturn(new SceneAnalysisProvider.Result(validFacts(), CALL));
    String body =
        mvc.perform(
                multipart("/api/v1/scene-analyses")
                    .file(jpeg())
                    .header(HttpHeaders.AUTHORIZATION, session.bearer()))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
    String id = JsonPath.read(body, "$.id");

    Session other = AuthTestClient.registerAndLogin(mvc, "someone-else@example.com");
    mvc.perform(
            get("/api/v1/scene-analyses/" + id).header(HttpHeaders.AUTHORIZATION, other.bearer()))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));
    mvc.perform(
            get("/api/v1/scene-analyses/does-not-exist")
                .header(HttpHeaders.AUTHORIZATION, session.bearer()))
        .andExpect(status().isNotFound());
  }

  @Test
  void requiresAuthentication() throws Exception {
    mvc.perform(multipart("/api/v1/scene-analyses").file(jpeg()))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));
    mvc.perform(get("/api/v1/scene-analyses/anything")).andExpect(status().isUnauthorized());
    verifyNoInteractions(provider);
  }

  @Test
  void rejectsInvalidUploadsWithoutCallingTheProvider() throws Exception {
    mvc.perform(
            multipart("/api/v1/scene-analyses").header(HttpHeaders.AUTHORIZATION, session.bearer()))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
        .andExpect(jsonPath("$.details[0].field").value("image"));

    var png = new MockMultipartFile("image", "frame.png", "image/png", TestImages.png(800, 600));
    mvc.perform(
            multipart("/api/v1/scene-analyses")
                .file(png)
                .header(HttpHeaders.AUTHORIZATION, session.bearer()))
        .andExpect(status().isUnsupportedMediaType())
        .andExpect(jsonPath("$.code").value("UNSUPPORTED_MEDIA_TYPE"));

    var tiny = new MockMultipartFile("image", "frame.jpg", "image/jpeg", TestImages.jpeg(200, 150));
    mvc.perform(
            multipart("/api/v1/scene-analyses")
                .file(tiny)
                .header(HttpHeaders.AUTHORIZATION, session.bearer()))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

    mvc.perform(
            multipart("/api/v1/scene-analyses")
                .file(jpeg())
                .param("additionalContext", "x".repeat(501))
                .header(HttpHeaders.AUTHORIZATION, session.bearer()))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.details[0].field").value("additionalContext"));

    mvc.perform(
            post("/api/v1/scene-analyses")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}")
                .header(HttpHeaders.AUTHORIZATION, session.bearer()))
        .andExpect(status().isUnsupportedMediaType());

    verifyNoInteractions(provider);
    assertThat(mongo.findAll(AiUsageRecord.class)).isEmpty();
  }

  @Test
  void providerFailuresBecomeDocumentedErrorsAndAreRecorded() throws Exception {
    doThrow(new SceneAnalysisException(Failure.REFUSED, "Model refused: internal text", CALL))
        .when(provider)
        .analyse(any(), any());
    mvc.perform(
            multipart("/api/v1/scene-analyses")
                .file(jpeg())
                .header(HttpHeaders.AUTHORIZATION, session.bearer()))
        .andExpect(status().isUnprocessableContent())
        .andExpect(jsonPath("$.code").value("ANALYSIS_REFUSED"))
        .andExpect(
            jsonPath("$.detail")
                .value("This frame couldn't be analysed. Try capturing a different view."));

    doThrow(new SceneAnalysisException(Failure.UNAVAILABLE, "503", null))
        .when(provider)
        .analyse(any(), any());
    mvc.perform(
            multipart("/api/v1/scene-analyses")
                .file(jpeg())
                .header(HttpHeaders.AUTHORIZATION, session.bearer()))
        .andExpect(status().isServiceUnavailable())
        .andExpect(jsonPath("$.code").value("ANALYSIS_UNAVAILABLE"))
        .andExpect(header().string(HttpHeaders.RETRY_AFTER, "30"));

    doThrow(new SceneAnalysisException(Failure.TIMEOUT, "slow", null))
        .when(provider)
        .analyse(any(), any());
    mvc.perform(
            multipart("/api/v1/scene-analyses")
                .file(jpeg())
                .header(HttpHeaders.AUTHORIZATION, session.bearer()))
        .andExpect(status().isGatewayTimeout())
        .andExpect(jsonPath("$.code").value("ANALYSIS_TIMEOUT"));

    doThrow(new SceneAnalysisException(Failure.INVALID_OUTPUT, "bad json", CALL))
        .when(provider)
        .analyse(any(), any());
    mvc.perform(
            multipart("/api/v1/scene-analyses")
                .file(jpeg())
                .header(HttpHeaders.AUTHORIZATION, session.bearer()))
        .andExpect(status().isBadGateway())
        .andExpect(jsonPath("$.code").value("ANALYSIS_FAILED"));

    assertThat(mongo.findAll(SceneAnalysis.class)).isEmpty();
    assertThat(mongo.findAll(AiUsageRecord.class))
        .extracting(AiUsageRecord::outcome)
        .containsExactlyInAnyOrder(
            Outcome.REFUSED, Outcome.UNAVAILABLE, Outcome.TIMEOUT, Outcome.INVALID_OUTPUT);
  }
}
