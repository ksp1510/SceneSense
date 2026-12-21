package com.scenesense.knowledge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.mongodb.MongoCommandException;
import com.mongodb.ServerAddress;
import com.scenesense.knowledge.KnowledgeRetriever.Hit;
import com.scenesense.knowledge.KnowledgeRetriever.Match;
import com.scenesense.knowledge.KnowledgeRetriever.Query;
import java.util.List;
import org.bson.BsonDocument;
import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.MongoTemplate;

/** Pipelines, fusion and the fallback; Atlas itself is checked by hand (PHASE-6-PLAN step 6d). */
class AtlasKnowledgeRetrieverTest {

  private static final AtlasSearchProperties PROPS =
      new AtlasSearchProperties("knowledge_vector", "knowledge_text", 1536, 150, true);

  private final MongoTemplate mongo = mock(MongoTemplate.class);
  private final KnowledgeRetriever fallback = mock(KnowledgeRetriever.class);
  private final AtlasKnowledgeRetriever retriever =
      new AtlasKnowledgeRetriever(mongo, PROPS, 0.25, fallback);

  private static KnowledgeChunk chunk(String id) {
    return new KnowledgeChunk(
        id,
        "s",
        id.split("#")[0],
        1,
        "H",
        "a",
        "t",
        new KnowledgeChunk.Tags(List.of(), List.of(), List.of(), List.of(), List.of()),
        Guide.Status.DRAFT,
        "h",
        null,
        null,
        null);
  }

  @Test
  void vectorSearchFiltersDraftsAndTopicKeepsTheSimilarityFloorAndLeavesOutVectors() {
    List<Document> pipeline =
        retriever.vectorPipeline(new Query("q", new double[] {0.1, 0.2}, "APERTURE", false, 10));
    Document stage = pipeline.get(0).get("$vectorSearch", Document.class);
    assertThat(stage.getString("index")).isEqualTo("knowledge_vector");
    assertThat(stage.getString("path")).isEqualTo("embedding");
    assertThat(stage.getList("queryVector", Double.class)).containsExactly(0.1, 0.2);
    assertThat(stage.getInteger("numCandidates")).isEqualTo(150);
    assertThat(stage.getInteger("limit")).isEqualTo(50);
    assertThat(stage.get("filter", Document.class).toJson())
        .isEqualTo("{\"$and\": [{\"status\": \"REVIEWED\"}, {\"tags.topics\": \"APERTURE\"}]}");
    // Cosine 0.25 is a vectorSearchScore of 0.625.
    assertThat(pipeline.get(2).toJson()).contains("\"$gte\": 0.625");
    assertThat(pipeline.get(3).toJson()).contains("\"embedding\": 0");
  }

  @Test
  void vectorSearchWithDraftsAndNoTopicHasNoFilter() {
    Document stage =
        retriever
            .vectorPipeline(new Query("q", new double[] {1}, null, true, 10))
            .get(0)
            .get("$vectorSearch", Document.class);
    assertThat(stage.containsKey("filter")).isFalse();
  }

  @Test
  void textSearchBoostsHeadingsAndFilters() {
    List<Document> pipeline =
        retriever.textPipeline(new Query("blur", null, "APERTURE", false, 10));
    String search = pipeline.get(0).toJson();
    assertThat(search)
        .contains("\"index\": \"knowledge_text\"")
        .contains("\"path\": \"heading\"")
        .contains("\"boost\": {\"value\": 2}")
        .contains("\"minimumShouldMatch\": 1")
        .contains("{\"equals\": {\"path\": \"status\", \"value\": \"REVIEWED\"}}")
        .contains("{\"equals\": {\"path\": \"tags.topics\", \"value\": \"APERTURE\"}}");
    assertThat(pipeline.get(1).getInteger("$limit")).isEqualTo(50);
  }

  @Test
  void fusesBothRankingsByReciprocalRank() {
    List<Hit> hits =
        AtlasKnowledgeRetriever.fuse(
            List.of(chunk("a#1#0"), chunk("b#1#0")), List.of(chunk("b#1#0"), chunk("c#1#0")), 10);
    assertThat(hits).extracting(h -> h.chunk().id()).containsExactly("b#1#0", "a#1#0", "c#1#0");
    assertThat(hits.get(0).matchedBy()).containsExactlyInAnyOrder(Match.SEMANTIC, Match.KEYWORD);
    assertThat(hits.get(1).matchedBy()).containsExactly(Match.SEMANTIC);
    assertThat(hits.get(0).score()).isEqualTo(1.0 / 62 + 1.0 / 61);
    assertThat(AtlasKnowledgeRetriever.fuse(List.of(chunk("a#1#0")), List.of(chunk("c#1#0")), 1))
        .extracting(h -> h.chunk().id())
        .containsExactly("a#1#0");
  }

  @Test
  void answersFromMemoryWhenAtlasCannotSearch() {
    when(mongo.getCollection(anyString()))
        .thenThrow(
            new MongoCommandException(
                BsonDocument.parse("{ok: 0, errmsg: 'index not found', code: 8}"),
                new ServerAddress()));
    var query = new Query("blur", null, null, true, 5);
    List<Hit> fromMemory = List.of(new Hit(chunk("a#1#0"), 1, java.util.Set.of(Match.KEYWORD)));
    when(fallback.search(query)).thenReturn(fromMemory);
    assertThat(retriever.search(query)).isSameAs(fromMemory);
  }

  @Test
  void loadingAndEmbeddingsGoThroughTheInMemoryCopy() {
    retriever.load(List.of(chunk("a#1#0")));
    verify(fallback).load(anyList());
    when(fallback.hasEmbeddings()).thenReturn(true);
    assertThat(retriever.hasEmbeddings()).isTrue();
  }

  @Test
  void indexDefinitionsUseTheConfiguredLengthAndNames() {
    var definitions =
        new AtlasSearchIndexes(mongo, new AtlasSearchProperties("v_idx", "t_idx", 3072, 150, true))
            .definitions();
    assertThat(definitions).extracting(d -> d.getString("name")).containsExactly("v_idx", "t_idx");
    assertThat(definitions)
        .extracting(d -> d.getString("type"))
        .containsExactly("vectorSearch", "search");
    assertThat(definitions.get(0).toJson()).contains("\"numDimensions\": 3072");
    assertThat(definitions.get(1).toJson())
        .contains("\"dynamic\": false")
        .contains("\"status\": {\"type\": \"token\"}");
  }
}
