package com.scenesense.history;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.scenesense.analysis.AiUsageRecord;
import com.scenesense.analysis.SceneAnalysis;
import com.scenesense.analysis.scene.SceneFacts;
import com.scenesense.support.AuthTestClient;
import com.scenesense.support.AuthTestClient.Session;
import com.scenesense.support.IntegrationTest;
import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.json.JsonMapper;

/** History end to end (PHASE-7-PLAN §4), on a real MongoDB. */
class HistoryIT extends IntegrationTest {

  private static final String GENERIC = "{\"genericProfileId\": \"aps-c-kit-zoom\"}";

  private Session session;
  private Session other;

  @BeforeEach
  void signIn() throws Exception {
    session = AuthTestClient.registerAndLogin(mvc, "history@example.com");
    other = AuthTestClient.registerAndLogin(mvc, "someone-else@example.com");
  }

  // --- Helpers ----------------------------------------------------------------------------

  static SceneFacts facts() {
    try (var in = new ClassPathResource("ai/valid-scene-facts.json").getInputStream()) {
      return JsonMapper.builder().build().readValue(in, SceneFacts.class);
    } catch (IOException e) {
      throw new IllegalStateException(e);
    }
  }

  private String analysis(String userId, Instant at) {
    String id =
        mongo
            .insert(
                new SceneAnalysis(
                    null,
                    userId,
                    at,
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
    mongo.insert(
        new AiUsageRecord(
            null,
            userId,
            AiUsageRecord.Operation.SCENE_ANALYSIS,
            AiUsageRecord.Outcome.SUCCESS,
            "test",
            "test-model",
            10,
            10,
            null,
            100,
            1,
            id,
            at));
    return id;
  }

  private ResultActions as(Session s, MockHttpServletRequestBuilder request) throws Exception {
    return mvc.perform(request.header(HttpHeaders.AUTHORIZATION, s.bearer()));
  }

  private ResultActions save(Session s, String analysisId, String equipment) throws Exception {
    return as(
        s,
        post("/api/v1/saved-recommendations")
            .contentType(MediaType.APPLICATION_JSON)
            .content(
                "{\"sceneAnalysisId\": \"%s\", \"intent\": \"BALANCED\", \"equipment\": %s}"
                    .formatted(analysisId, equipment)));
  }

  private String saveId(Session s, String analysisId) throws Exception {
    String body =
        save(s, analysisId, GENERIC)
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
    return JsonPath.read(body, "$.id");
  }

  // --- Listing ----------------------------------------------------------------------------

  @Test
  void listsTheUsersAnalysesNewestFirstAPageAtATime() throws Exception {
    Instant base = Instant.parse("2026-12-01T10:00:00Z");
    String a1 = analysis(session.userId(), base);
    String a2 = analysis(session.userId(), base.plusSeconds(60));
    String a3 = analysis(session.userId(), base.plusSeconds(120));
    analysis(other.userId(), base.plusSeconds(180));

    String first =
        as(session, get("/api/v1/scene-analyses").param("limit", "2"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.total").value(3))
            .andExpect(jsonPath("$.items[*].id", contains(a3, a2)))
            .andExpect(jsonPath("$.items[0].sceneCategory").value("LANDSCAPE"))
            .andExpect(jsonPath("$.items[0].primarySubject").isNotEmpty())
            .andExpect(jsonPath("$.items[0].hasThumbnail").value(false))
            .andExpect(jsonPath("$.items[0].savedCount").value(0))
            .andExpect(jsonPath("$.items[0].facts").doesNotExist())
            .andExpect(jsonPath("$.nextCursor").isNotEmpty())
            .andReturn()
            .getResponse()
            .getContentAsString();
    String cursor = JsonPath.read(first, "$.nextCursor");

    as(session, get("/api/v1/scene-analyses").param("limit", "2").param("cursor", cursor))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.items[*].id", contains(a1)))
        .andExpect(jsonPath("$.nextCursor").value(nullValue()));

    as(session, get("/api/v1/scene-analyses").param("cursor", "not-a-cursor"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.details[0].field").value("cursor"));
    as(session, get("/api/v1/scene-analyses").param("limit", "51"))
        .andExpect(status().isBadRequest());
    mvc.perform(get("/api/v1/scene-analyses")).andExpect(status().isUnauthorized());
  }

  @Test
  void filtersToScenesWithAFavouriteAndCountsSavedOnes() throws Exception {
    String plain = analysis(session.userId(), Instant.parse("2026-12-01T10:00:00Z"));
    String starred = analysis(session.userId(), Instant.parse("2026-12-01T11:00:00Z"));
    saveId(session, plain);
    String fav = saveId(session, starred);
    saveId(session, starred);
    as(
            session,
            put("/api/v1/saved-recommendations/" + fav + "/favourite")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"favourite\": true}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.favourite").value(true));

    as(session, get("/api/v1/scene-analyses"))
        .andExpect(jsonPath("$.items[0].savedCount").value(2))
        .andExpect(jsonPath("$.items[0].favouriteCount").value(1))
        .andExpect(jsonPath("$.items[1].savedCount").value(1));
    as(session, get("/api/v1/scene-analyses").param("favourites", "true"))
        .andExpect(jsonPath("$.total").value(1))
        .andExpect(jsonPath("$.items[*].id", contains(starred)));
  }

  // --- Detail and notes -------------------------------------------------------------------

  @Test
  void showsAnAnalysisWithItsNoteAndSavedRecommendations() throws Exception {
    String id = analysis(session.userId(), Instant.now());
    String savedId = saveId(session, id);

    as(
            session,
            put("/api/v1/scene-analyses/" + id + "/note")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"note\": \"  Golden hour on the ridge  \"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.note").value("Golden hour on the ridge"));

    as(session, get("/api/v1/scene-analyses/" + id))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.note").value("Golden hour on the ridge"))
        .andExpect(jsonPath("$.hasThumbnail").value(false))
        .andExpect(jsonPath("$.savedRecommendations", hasSize(1)))
        .andExpect(jsonPath("$.savedRecommendations[0].id").value(savedId))
        .andExpect(jsonPath("$.savedRecommendations[0].intent").value("BALANCED"))
        .andExpect(jsonPath("$.savedRecommendations[0].equipmentLabel").isNotEmpty())
        .andExpect(jsonPath("$.savedRecommendations[0].hasFeedback").value(false))
        .andExpect(jsonPath("$.savedRecommendations[0].recommendation").doesNotExist());
    as(session, get("/api/v1/scene-analyses"))
        .andExpect(jsonPath("$.items[0].noteExcerpt").value("Golden hour on the ridge"));

    as(
            session,
            put("/api/v1/scene-analyses/" + id + "/note")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"note\": \"" + "x".repeat(1001) + "\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.details[0].field").value("note"));
    as(
            session,
            put("/api/v1/scene-analyses/" + id + "/note")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"note\": \"   \"}"))
        .andExpect(jsonPath("$.note").value(nullValue()));
  }

  @Test
  void anotherUsersHistoryIsNotFound() throws Exception {
    String id = analysis(session.userId(), Instant.now());
    String savedId = saveId(session, id);

    as(other, get("/api/v1/scene-analyses/" + id)).andExpect(status().isNotFound());
    as(
            other,
            put("/api/v1/scene-analyses/" + id + "/note")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"note\": \"mine now\"}"))
        .andExpect(status().isNotFound());
    as(other, delete("/api/v1/scene-analyses/" + id)).andExpect(status().isNotFound());
    as(other, get("/api/v1/scene-analyses/" + id + "/thumbnail")).andExpect(status().isNotFound());
    as(other, get("/api/v1/saved-recommendations/" + savedId)).andExpect(status().isNotFound());
    as(other, delete("/api/v1/saved-recommendations/" + savedId)).andExpect(status().isNotFound());
    save(other, id, GENERIC).andExpect(status().isNotFound());
    as(other, get("/api/v1/scene-analyses/not-an-id")).andExpect(status().isNotFound());

    assertThat(mongo.findById(id, SceneAnalysis.class)).isNotNull();
    assertThat(mongo.findById(savedId, SavedRecommendation.class)).isNotNull();
  }

  // --- Saving -----------------------------------------------------------------------------

  @Test
  void savesWhatTheEngineProducedWithTheRequestAsSent() throws Exception {
    String id = analysis(session.userId(), Instant.now());
    String live =
        as(
                session,
                post("/api/v1/recommendations")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        "{\"sceneAnalysisId\": \"%s\", \"intent\": \"BALANCED\", \"equipment\": %s}"
                            .formatted(id, GENERIC)))
            .andReturn()
            .getResponse()
            .getContentAsString();

    var response =
        save(session, id, GENERIC)
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.sceneAnalysisId").value(id))
            .andExpect(jsonPath("$.favourite").value(false))
            .andExpect(jsonPath("$.intent").value("BALANCED"))
            .andExpect(jsonPath("$.equipmentLabel").isNotEmpty())
            .andExpect(jsonPath("$.feedback").value(nullValue()))
            .andExpect(jsonPath("$.currentEngineVersion").value("photography-engine.v1"))
            .andReturn()
            .getResponse();
    String savedId = JsonPath.read(response.getContentAsString(), "$.id");
    assertThat(response.getHeader(HttpHeaders.LOCATION))
        .isEqualTo("/api/v1/saved-recommendations/" + savedId);

    var mapper = JsonMapper.shared();
    var snapshot = mapper.readTree(response.getContentAsString()).get("recommendation");
    assertThat(snapshot).isEqualTo(mapper.readTree(live));
    Map<String, Object> request = mongo.findById(savedId, SavedRecommendation.class).request();
    assertThat(request.keySet())
        .containsExactlyInAnyOrder(
            "sceneAnalysisId", "intent", "focalLengthMm", "meterReading", "equipment");

    // A client can't store settings of its own: extra fields never reach the snapshot.
    int status =
        as(
                session,
                post("/api/v1/saved-recommendations")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        ("{\"sceneAnalysisId\": \"%s\", \"intent\": \"BALANCED\", \"equipment\": %s,"
                                + " \"recommendation\": {\"settings\": []}, \"settings\":"
                                + " [{\"setting\": \"ISO\", \"value\": \"999999\"}]}")
                            .formatted(id, GENERIC)))
            .andReturn()
            .getResponse()
            .getStatus();
    assertThat(status).isIn(201, 400);
    for (SavedRecommendation stored : mongo.findAll(SavedRecommendation.class)) {
      tools.jackson.databind.JsonNode snapshotTree = mapper.valueToTree(stored.response());
      assertThat(snapshotTree).isEqualTo(mapper.readTree(live));
      assertThat(stored.request().keySet())
          .containsExactlyInAnyOrder(
              "sceneAnalysisId", "intent", "focalLengthMm", "meterReading", "equipment");
    }
    save(session, id, "{\"genericProfileId\": \"no-such-profile\"}")
        .andExpect(status().isBadRequest());
    as(session, get("/api/v1/saved-recommendations/" + savedId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.recommendation.settings").isArray());
  }

  @Test
  void feedbackIsValidatedAndReplaced() throws Exception {
    String savedId = saveId(session, analysis(session.userId(), Instant.now()));
    String path = "/api/v1/saved-recommendations/" + savedId + "/feedback";

    as(session, put(path).contentType(MediaType.APPLICATION_JSON).content("{\"outcomes\": []}"))
        .andExpect(status().isBadRequest());
    as(
            session,
            put(path)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"outcomes\": [\"WORKED\", \"TOO_DARK\"]}"))
        .andExpect(status().isBadRequest());
    as(
            session,
            put(path)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"outcomes\": [\"MAGIC\"]}"))
        .andExpect(status().isBadRequest());
    as(
            session,
            put(path)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"outcomes\": [\"TOO_DARK\"], \"comment\": \"" + "x".repeat(501) + "\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.details[0].field").value("comment"));

    as(
            session,
            put(path)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"outcomes\": [\"TOO_MUCH_NOISE\", \"TOO_DARK\"], \"comment\": \" Indoors \"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.feedback.outcomes", contains("TOO_DARK", "TOO_MUCH_NOISE")))
        .andExpect(jsonPath("$.feedback.comment").value("Indoors"));
    as(
            session,
            put(path)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"outcomes\": [\"WORKED\"]}"))
        .andExpect(jsonPath("$.feedback.outcomes", contains("WORKED")))
        .andExpect(jsonPath("$.feedback.comment").value(nullValue()));
  }

  // --- Deletion ---------------------------------------------------------------------------

  @Test
  void deletingAnAnalysisRemovesEverythingAttachedAndUnlinksItsCost() throws Exception {
    String id = analysis(session.userId(), Instant.now());
    String kept = analysis(session.userId(), Instant.now());
    saveId(session, id);
    String keptSaved = saveId(session, kept);

    as(session, delete("/api/v1/scene-analyses/" + id)).andExpect(status().isNoContent());

    assertThat(mongo.findById(id, SceneAnalysis.class)).isNull();
    assertThat(mongo.findAll(SavedRecommendation.class))
        .extracting(SavedRecommendation::id)
        .containsExactly(keptSaved);
    List<AiUsageRecord> usage = mongo.findAll(AiUsageRecord.class);
    assertThat(usage).hasSize(2);
    assertThat(usage).extracting(AiUsageRecord::analysisId).containsExactlyInAnyOrder(null, kept);
    as(session, get("/api/v1/scene-analyses/" + id)).andExpect(status().isNotFound());
    as(session, delete("/api/v1/scene-analyses/" + id)).andExpect(status().isNotFound());
  }

  @Test
  void deletingASavedRecommendationKeepsTheAnalysis() throws Exception {
    String id = analysis(session.userId(), Instant.now());
    String savedId = saveId(session, id);
    as(session, delete("/api/v1/saved-recommendations/" + savedId))
        .andExpect(status().isNoContent());
    as(session, get("/api/v1/scene-analyses/" + id))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.savedRecommendations", hasSize(0)));
  }

  @Test
  void deletingAllHistoryNeedsConfirmationAndTouchesOnlyTheCaller() throws Exception {
    String mine = analysis(session.userId(), Instant.now());
    saveId(session, mine);
    String theirs = analysis(other.userId(), Instant.now());
    String theirSaved = saveId(other, theirs);

    as(session, delete("/api/v1/scene-analyses")).andExpect(status().isBadRequest());
    assertThat(mongo.findById(mine, SceneAnalysis.class)).isNotNull();

    as(session, delete("/api/v1/scene-analyses").param("confirm", "all"))
        .andExpect(status().isNoContent());
    as(session, get("/api/v1/scene-analyses")).andExpect(jsonPath("$.total").value(0));
    assertThat(mongo.findById(theirs, SceneAnalysis.class)).isNotNull();
    assertThat(mongo.findById(theirSaved, SavedRecommendation.class)).isNotNull();
    assertThat(mongo.findAll(AiUsageRecord.class))
        .extracting(AiUsageRecord::analysisId)
        .containsExactlyInAnyOrder(null, theirs);
  }

  @Test
  void aThumbnailIsServedPrivatelyAndCanBeRemoved() throws Exception {
    String id = analysis(session.userId(), Instant.now());
    byte[] jpeg = com.scenesense.analysis.TestImages.jpeg(320, 240);
    mongo.updateFirst(
        org.springframework.data.mongodb.core.query.Query.query(
            org.springframework.data.mongodb.core.query.Criteria.where("id").is(id)),
        new org.springframework.data.mongodb.core.query.Update()
            .set(
                "thumbnail",
                new SceneAnalysis.Thumbnail("image/jpeg", 320, 240, jpeg.length, jpeg)),
        SceneAnalysis.class);

    as(session, get("/api/v1/scene-analyses"))
        .andExpect(jsonPath("$.items[0].hasThumbnail").value(true));
    byte[] served =
        as(session, get("/api/v1/scene-analyses/" + id + "/thumbnail"))
            .andExpect(status().isOk())
            .andExpect(header().string(HttpHeaders.CONTENT_TYPE, "image/jpeg"))
            .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-cache, private"))
            .andReturn()
            .getResponse()
            .getContentAsByteArray();
    assertThat(served).isEqualTo(jpeg);

    as(session, delete("/api/v1/scene-analyses/" + id + "/thumbnail"))
        .andExpect(status().isNoContent());
    as(session, get("/api/v1/scene-analyses/" + id + "/thumbnail"))
        .andExpect(status().isNotFound());
    as(session, get("/api/v1/scene-analyses/" + id))
        .andExpect(jsonPath("$.hasThumbnail").value(false));
  }
}
