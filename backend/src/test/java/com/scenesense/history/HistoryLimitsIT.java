package com.scenesense.history;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.scenesense.analysis.SceneAnalysis;
import com.scenesense.support.AuthTestClient;
import com.scenesense.support.IntegrationTest;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;

/** Saved-recommendation limit and the write allowance; deletion is never limited (H6, H9). */
@TestPropertySource(
    properties = {
      "scenesense.rate-limit.enabled=true",
      "scenesense.history.max-saved-per-analysis=2",
      "scenesense.history.writes-per-user.capacity=3"
    })
class HistoryLimitsIT extends IntegrationTest {

  @Test
  void limitsSavesAndWritesButNeverDeletion() throws Exception {
    var session = AuthTestClient.registerAndLogin(mvc, "limits@example.com");
    String id =
        mongo
            .insert(
                new SceneAnalysis(
                    null,
                    session.userId(),
                    Instant.now(),
                    HistoryIT.facts(),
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
    var save =
        post("/api/v1/saved-recommendations")
            .header(HttpHeaders.AUTHORIZATION, session.bearer())
            .contentType(MediaType.APPLICATION_JSON)
            .content(
                "{\"sceneAnalysisId\": \""
                    + id
                    + "\", \"equipment\": {\"genericProfileId\":"
                    + " \"aps-c-kit-zoom\"}}");

    mvc.perform(save).andExpect(status().isCreated());
    mvc.perform(save).andExpect(status().isCreated());
    // The third is over the per-scene limit (and uses the last write).
    mvc.perform(save).andExpect(status().isConflict());
    mvc.perform(
            put("/api/v1/scene-analyses/" + id + "/note")
                .header(HttpHeaders.AUTHORIZATION, session.bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"note\": \"one more\"}"))
        .andExpect(status().isTooManyRequests())
        .andExpect(header().exists(HttpHeaders.RETRY_AFTER));

    mvc.perform(
            delete("/api/v1/scene-analyses/" + id)
                .header(HttpHeaders.AUTHORIZATION, session.bearer()))
        .andExpect(status().isNoContent());
  }
}
