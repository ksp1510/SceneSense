package com.scenesense.analysis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.scenesense.support.AuthTestClient;
import com.scenesense.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;

/** Without OPENAI_API_KEY the app still runs, and analysis answers 503 without recording usage. */
class SceneAnalysisNotConfiguredIT extends IntegrationTest {

  @Test
  void analysisIsUnavailableWithoutAKey() throws Exception {
    var session = AuthTestClient.registerAndLogin(mvc, "nokey@example.com");
    mvc.perform(
            multipart("/api/v1/scene-analyses")
                .file(SceneAnalysisIT.jpeg())
                .header(HttpHeaders.AUTHORIZATION, session.bearer()))
        .andExpect(status().isServiceUnavailable())
        .andExpect(jsonPath("$.code").value("ANALYSIS_UNAVAILABLE"))
        .andExpect(jsonPath("$.detail").value("Scene analysis isn't set up on this server."));
    assertThat(mongo.findAll(AiUsageRecord.class)).isEmpty();
  }
}
