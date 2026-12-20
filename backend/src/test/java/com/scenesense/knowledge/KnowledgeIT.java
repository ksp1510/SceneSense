package com.scenesense.knowledge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.scenesense.analysis.AiUsageRecord;
import com.scenesense.support.AuthTestClient;
import com.scenesense.support.IntegrationTest;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** The knowledge API over the mock test guides, with the embedding provider mocked. */
class KnowledgeIT extends IntegrationTest {

  @MockitoBean EmbeddingProvider embeddings;
  @Autowired KnowledgeIngestor ingestor;
  @Autowired KnowledgeIndex index;
  @Autowired KnowledgeChunkRepository chunks;

  private AuthTestClient.Session session;

  /** Mock vectors: passages and queries about motion point one way, everything else another. */
  private static double[] vector(String text) {
    String t = text.toLowerCase();
    return t.contains("motion") || t.contains("shake") || t.contains("action")
        ? new double[] {0, 1}
        : new double[] {1, 0};
  }

  private static EmbeddingProvider.Result result(List<String> texts) {
    return new EmbeddingProvider.Result(
        texts.stream().map(KnowledgeIT::vector).toList(),
        "test",
        "test-embedding-model",
        10L * texts.size(),
        null,
        Duration.ofMillis(5),
        1);
  }

  @BeforeEach
  void setUp() throws Exception {
    session = AuthTestClient.registerAndLogin(mvc, "knowledge@example.com");
  }

  private void ingestWithEmbeddings() {
    when(embeddings.available()).thenReturn(true);
    when(embeddings.embed(anyList())).thenAnswer(i -> result(i.getArgument(0)));
    when(embeddings.embedQuery(anyString()))
        .thenAnswer(i -> result(List.of((String) i.getArgument(0))));
    ingestor.ingest();
    index.reload();
  }

  private void ingestWithoutEmbeddings() {
    when(embeddings.available()).thenReturn(false);
    ingestor.ingest();
    index.reload();
  }

  private ResultActions as(MockHttpServletRequestBuilder request) throws Exception {
    return mvc.perform(request.header(HttpHeaders.AUTHORIZATION, session.bearer()));
  }

  @Test
  void requiresSignIn() throws Exception {
    mvc.perform(get("/api/v1/knowledge/topics")).andExpect(status().isUnauthorized());
    mvc.perform(get("/api/v1/knowledge/search").param("q", "aperture"))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void listsTopicsWithTheirGuidesIncludingLabelledDrafts() throws Exception {
    as(get("/api/v1/knowledge/topics"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[*].id", contains("APERTURE", "SHUTTER_SPEED", "NIGHT")))
        .andExpect(jsonPath("$[0].guides[0].slug").value("aperture"))
        .andExpect(jsonPath("$[0].guides[0].status").value("REVIEWED"))
        .andExpect(jsonPath("$[1].guides[0].status").value("DRAFT"))
        .andExpect(jsonPath("$[2].guides").isEmpty());
  }

  @Test
  void returnsAGuideWithSectionsAndSources() throws Exception {
    as(get("/api/v1/knowledge/guides/aperture"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.title").value("Aperture (test guide)"))
        .andExpect(jsonPath("$.sections[0].anchor").value("what-aperture-changes"))
        .andExpect(jsonPath("$.sections[0].blocks[0].type").value("PARAGRAPH"))
        .andExpect(
            jsonPath("$.sections[0].blocks[1].items[0]")
                .value("A low f-number such as f/1.8 means a wide opening."))
        .andExpect(jsonPath("$.sections[1].tags.intents", contains("BOKEH", "PORTRAIT")))
        .andExpect(jsonPath("$.sources[*].id", contains("test-guides", "test-reference")))
        .andExpect(jsonPath("$.sources[1].url").value("https://example.com/reference"));
    as(get("/api/v1/knowledge/guides/no-such-guide")).andExpect(status().isNotFound());
  }

  @Test
  void describesASource() throws Exception {
    as(get("/api/v1/knowledge/sources/test-reference"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.licence").value("LINK_ONLY"))
        .andExpect(jsonPath("$.ingested").value(false));
    as(get("/api/v1/knowledge/sources/nope")).andExpect(status().isNotFound());
  }

  @Test
  void validatesSearches() throws Exception {
    as(get("/api/v1/knowledge/search")).andExpect(status().isBadRequest());
    as(get("/api/v1/knowledge/search").param("q", " a "))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.details[0].field").value("q"));
    as(get("/api/v1/knowledge/search").param("q", "x".repeat(201)))
        .andExpect(status().isBadRequest());
    as(get("/api/v1/knowledge/search").param("q", "x".repeat(200))).andExpect(status().isOk());
    as(get("/api/v1/knowledge/search").param("q", "aperture").param("topic", "COOKING"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.details[0].field").value("topic"));
  }

  @Test
  void searchesByKeywordWhenEmbeddingsAreNotConfigured() throws Exception {
    ingestWithoutEmbeddings();
    assertThat(chunks.findAll()).hasSize(4).allSatisfy(c -> assertThat(c.embedding()).isNull());
    as(get("/api/v1/knowledge/search").param("q", "background"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.mode").value("KEYWORD_ONLY"))
        .andExpect(jsonPath("$.items[0].guideSlug").value("aperture"))
        .andExpect(jsonPath("$.items[0].anchor").value("blurring-the-background"))
        .andExpect(jsonPath("$.items[0].source.id").value("test-guides"))
        .andExpect(jsonPath("$.items[0].matchedBy", contains("KEYWORD")));
    assertThat(mongo.findAll(AiUsageRecord.class)).isEmpty();
  }

  @Test
  void searchesByMeaningAndRecordsUsage() throws Exception {
    ingestWithEmbeddings();
    // Passages record the configured model, so a versioned name in OpenAI's reply doesn't
    // trigger re-embedding on every start.
    assertThat(chunks.findAll())
        .allSatisfy(c -> assertThat(c.embeddingModel()).isEqualTo("text-embedding-3-small"));
    as(get("/api/v1/knowledge/search").param("q", "halt the action"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.mode").value("SEMANTIC_AND_KEYWORD"))
        .andExpect(jsonPath("$.items[0].guideSlug").value("shutter-speed"))
        .andExpect(jsonPath("$.items[0].status").value("DRAFT"))
        .andExpect(jsonPath("$.items[0].matchedBy", contains("SEMANTIC")));
    as(get("/api/v1/knowledge/search").param("q", "motion").param("topic", "APERTURE"))
        .andExpect(
            jsonPath(
                "$.items[*].guideSlug",
                org.hamcrest.Matchers.everyItem(org.hamcrest.Matchers.is("aperture"))));

    List<AiUsageRecord> usage = mongo.findAll(AiUsageRecord.class);
    assertThat(usage)
        .allSatisfy(u -> assertThat(u.operation()).isEqualTo(AiUsageRecord.Operation.EMBEDDING));
    assertThat(usage).filteredOn(u -> u.userId() == null).hasSize(1);
    assertThat(usage).filteredOn(u -> session.userId().equals(u.userId())).hasSize(2);
  }

  @Test
  void fallsBackToKeywordsWhenTheQueryCannotBeEmbedded() throws Exception {
    ingestWithEmbeddings();
    when(embeddings.embedQuery(anyString()))
        .thenThrow(new EmbeddingProvider.EmbeddingException("down", 1, null));
    as(get("/api/v1/knowledge/search").param("q", "background"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.mode").value("KEYWORD_ONLY"))
        .andExpect(jsonPath("$.items[0].anchor").value("blurring-the-background"));
    assertThat(mongo.findAll(AiUsageRecord.class))
        .filteredOn(u -> u.outcome() == AiUsageRecord.Outcome.UNAVAILABLE)
        .singleElement()
        .satisfies(u -> assertThat(u.userId()).isEqualTo(session.userId()));
  }

  private static com.scenesense.analysis.scene.SceneFacts facts() {
    try (var in =
        new org.springframework.core.io.ClassPathResource("ai/valid-scene-facts.json")
            .getInputStream()) {
      return tools.jackson.databind.json.JsonMapper.builder()
          .build()
          .readValue(in, com.scenesense.analysis.scene.SceneFacts.class);
    } catch (java.io.IOException e) {
      throw new IllegalStateException(e);
    }
  }

  private String storeAnalysis(String userId) {
    return mongo
        .insert(
            new com.scenesense.analysis.SceneAnalysis(
                null,
                userId,
                java.time.Instant.now(),
                facts(),
                null,
                new com.scenesense.analysis.SceneAnalysis.ImageInfo(
                    "image/jpeg", 1024, 768, 50_000),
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

  @Test
  void relatedReadingForTheUsersOwnSceneOnly() throws Exception {
    ingestWithoutEmbeddings();
    String id = storeAnalysis(session.userId());
    // The test scene is a landscape with high dynamic range.
    as(get("/api/v1/knowledge/related").param("sceneAnalysisId", id).param("intent", "BOKEH"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.sceneAnalysisId").value(id))
        .andExpect(jsonPath("$.intent").value("BOKEH"))
        .andExpect(jsonPath("$.mode").value("KEYWORD_ONLY"))
        .andExpect(jsonPath("$.items[0].anchor").value("blurring-the-background"))
        .andExpect(
            jsonPath(
                "$.items",
                org.hamcrest.Matchers.hasSize(org.hamcrest.Matchers.lessThanOrEqualTo(3))));
    as(get("/api/v1/knowledge/related").param("sceneAnalysisId", id))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.intent").value("BALANCED"));

    var other = AuthTestClient.registerAndLogin(mvc, "someone-else@example.com");
    mvc.perform(
            get("/api/v1/knowledge/related")
                .param("sceneAnalysisId", id)
                .header(HttpHeaders.AUTHORIZATION, other.bearer()))
        .andExpect(status().isNotFound());
    as(get("/api/v1/knowledge/related").param("sceneAnalysisId", id).param("intent", "SEPIA"))
        .andExpect(status().isBadRequest());
    as(get("/api/v1/knowledge/related")).andExpect(status().isBadRequest());
    mvc.perform(get("/api/v1/knowledge/related").param("sceneAnalysisId", id))
        .andExpect(status().isUnauthorized());
  }
}
