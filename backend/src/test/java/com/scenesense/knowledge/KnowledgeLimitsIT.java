package com.scenesense.knowledge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.scenesense.support.AuthTestClient;
import com.scenesense.support.IntegrationTest;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** The search allowance (K10) and hiding guides not yet reviewed (K3). */
@TestPropertySource(
    properties = {
      "scenesense.rate-limit.enabled=true",
      "scenesense.knowledge.search-per-user.capacity=2",
      "scenesense.knowledge.ask-per-user.capacity=1",
      "scenesense.knowledge.show-drafts=false"
    })
class KnowledgeLimitsIT extends IntegrationTest {

  @MockitoBean AnswerProvider answers;
  @Autowired KnowledgeIngestor ingestor;
  @Autowired KnowledgeIndex index;

  @Test
  void limitsQuestionsPerUserAndSendsNoDraftPassages() throws Exception {
    ingestor.ingest();
    index.reload();
    when(answers.available()).thenReturn(true);
    when(answers.answer(anyString(), anyList()))
        .thenReturn(
            new AnswerProvider.Result(
                AnswerProvider.Status.NOT_COVERED, List.of(), KnowledgeAskIT.CALL));
    var session = AuthTestClient.registerAndLogin(mvc, "ask-limit@example.com");
    // "shutter" and "motion" match only the draft guide, "aperture" the reviewed one.
    var ask =
        post("/api/v1/knowledge/ask")
            .header(HttpHeaders.AUTHORIZATION, session.bearer())
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"question\":\"aperture shutter motion\"}");
    mvc.perform(ask).andExpect(status().isOk());
    mvc.perform(ask)
        .andExpect(status().isTooManyRequests())
        .andExpect(header().exists(HttpHeaders.RETRY_AFTER));
    @SuppressWarnings("unchecked")
    ArgumentCaptor<List<AnswerProvider.Passage>> sent = ArgumentCaptor.forClass(List.class);
    verify(answers).answer(anyString(), sent.capture());
    assertThat(sent.getValue())
        .isNotEmpty()
        .allMatch(p -> p.guideTitle().equals("Aperture (test guide)"));
  }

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
