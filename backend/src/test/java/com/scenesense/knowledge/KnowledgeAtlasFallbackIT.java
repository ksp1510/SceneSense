package com.scenesense.knowledge;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.scenesense.support.AuthTestClient;
import com.scenesense.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.TestPropertySource;

/**
 * Atlas retrieval selected against a MongoDB without Atlas Search (the local test database): the
 * application starts, index creation fails quietly, and searches are answered from memory.
 */
@TestPropertySource(properties = "scenesense.knowledge.retriever=atlas")
class KnowledgeAtlasFallbackIT extends IntegrationTest {

  @Autowired KnowledgeRetriever retriever;
  @Autowired KnowledgeIngestor ingestor;
  @Autowired KnowledgeIndex index;

  @Test
  void searchesFallBackToMemoryWithoutAtlas() throws Exception {
    org.assertj.core.api.Assertions.assertThat(retriever)
        .isInstanceOf(AtlasKnowledgeRetriever.class);
    ingestor.ingest();
    index.reload();
    var session = AuthTestClient.registerAndLogin(mvc, "atlas-fallback@example.com");
    mvc.perform(
            get("/api/v1/knowledge/search")
                .param("q", "blur the background")
                .header(HttpHeaders.AUTHORIZATION, session.bearer()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.mode").value("KEYWORD_ONLY"))
        .andExpect(jsonPath("$.items[0].anchor").value("blurring-the-background"));
  }
}
