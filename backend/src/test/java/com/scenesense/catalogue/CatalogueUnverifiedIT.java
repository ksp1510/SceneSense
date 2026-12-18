package com.scenesense.catalogue;

import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.scenesense.support.AuthTestClient;
import com.scenesense.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.TestPropertySource;

/** With unverified entries switched on for local review (PHASE-4-PLAN D4). */
@TestPropertySource(properties = "scenesense.catalogue.show-unverified=true")
class CatalogueUnverifiedIT extends IntegrationTest {

  @Test
  void offersUnverifiedEntriesMarkedAsSuch() throws Exception {
    var session = AuthTestClient.registerAndLogin(mvc, "reviewer@example.com");
    mvc.perform(get("/api/v1/cameras").header(HttpHeaders.AUTHORIZATION, session.bearer()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[*].id", hasItem("example-unverified-body")));
    mvc.perform(
            get("/api/v1/cameras/example-unverified-body")
                .header(HttpHeaders.AUTHORIZATION, session.bearer()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.verification.status").value("UNVERIFIED"));
    mvc.perform(
            get("/api/v1/lenses?cameraId=example-full-frame-body")
                .header(HttpHeaders.AUTHORIZATION, session.bearer()))
        .andExpect(jsonPath("$[*].id", hasItem("example-unverified-prime")));
  }
}
