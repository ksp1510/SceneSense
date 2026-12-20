package com.scenesense.knowledge;

import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.scenesense.support.AuthTestClient;
import com.scenesense.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.TestPropertySource;

/** The search allowance (K10) and hiding guides not yet reviewed (K3). */
@TestPropertySource(
    properties = {
      "scenesense.rate-limit.enabled=true",
      "scenesense.knowledge.search-per-user.capacity=2",
      "scenesense.knowledge.show-drafts=false"
    })
class KnowledgeLimitsIT extends IntegrationTest {

  @Test
  void limitsSearchesPerUser() throws Exception {
    var session = AuthTestClient.registerAndLogin(mvc, "search-limit@example.com");
    var search =
        get("/api/v1/knowledge/search")
            .param("q", "aperture")
            .header(HttpHeaders.AUTHORIZATION, session.bearer());
    mvc.perform(search).andExpect(status().isOk());
    mvc.perform(search).andExpect(status().isOk());
    mvc.perform(search)
        .andExpect(status().isTooManyRequests())
        .andExpect(header().exists(HttpHeaders.RETRY_AFTER));
    // Reading guides isn't limited.
    mvc.perform(get("/api/v1/knowledge/topics").header(HttpHeaders.AUTHORIZATION, session.bearer()))
        .andExpect(status().isOk());
  }

  @Test
  void hidesDraftsWhenConfigured() throws Exception {
    var session = AuthTestClient.registerAndLogin(mvc, "drafts@example.com");
    mvc.perform(get("/api/v1/knowledge/topics").header(HttpHeaders.AUTHORIZATION, session.bearer()))
        .andExpect(jsonPath("$[0].guides[*].slug", contains("aperture")))
        .andExpect(jsonPath("$[1].guides").isEmpty());
    mvc.perform(
            get("/api/v1/knowledge/guides/shutter-speed")
                .header(HttpHeaders.AUTHORIZATION, session.bearer()))
        .andExpect(status().isNotFound());
  }
}
