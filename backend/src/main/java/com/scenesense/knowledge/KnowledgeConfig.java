package com.scenesense.knowledge;

import com.scenesense.ai.EmbeddingProperties;
import com.scenesense.analysis.AiUsageRepository;
import com.scenesense.analysis.SceneAnalysisService;
import com.scenesense.security.RateLimiter;
import com.scenesense.users.UserService;
import java.time.Clock;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.mongodb.core.MongoTemplate;
import tools.jackson.databind.json.JsonMapper;

/** Wires the knowledge engine (PHASE-6-PLAN §6, step 6a). */
@Configuration(proxyBeanMethods = false)
public class KnowledgeConfig {

  @Bean
  KnowledgeLibrary knowledgeLibrary(KnowledgeProperties properties, JsonMapper jsonMapper) {
    return KnowledgeLibrary.load(properties.index(), jsonMapper);
  }

  @Bean
  LearnMoreLinker learnMoreLinker(KnowledgeLibrary library, KnowledgeProperties properties) {
    return new LearnMoreLinker(library, properties.showDrafts());
  }

  @Bean
  KnowledgeRetriever knowledgeRetriever(
      KnowledgeProperties properties, AtlasSearchProperties atlas, MongoTemplate mongo) {
    var memory = new InMemoryKnowledgeRetriever(properties.minSimilarity());
    if (properties.retriever() == KnowledgeProperties.Retriever.ATLAS) {
      return new AtlasKnowledgeRetriever(mongo, atlas, properties.minSimilarity(), memory);
    }
    return memory;
  }

  @Bean
  KnowledgeIngestor knowledgeIngestor(
      KnowledgeLibrary library,
      KnowledgeChunkRepository repository,
      EmbeddingProvider embeddings,
      EmbeddingProperties embeddingProperties,
      AiUsageRepository usage,
      KnowledgeProperties properties,
      Clock clock) {
    return new KnowledgeIngestor(
        library,
        repository,
        embeddings,
        embeddingProperties,
        usage,
        new Chunker(properties.maxChunkCharacters()),
        clock);
  }

  @Bean
  KnowledgeService knowledgeService(
      KnowledgeLibrary library,
      KnowledgeIndex index,
      KnowledgeRetriever retriever,
      EmbeddingProvider embeddings,
      EmbeddingProperties embeddingProperties,
      KnowledgeProperties properties,
      RateLimiter rateLimiter,
      AiUsageRepository usage,
      Clock clock,
      SceneAnalysisService analyses,
      AnswerProvider answers,
      UserService users) {
    return new KnowledgeService(
        library,
        index,
        retriever,
        embeddings,
        embeddingProperties,
        properties,
        rateLimiter,
        usage,
        clock,
        analyses,
        answers,
        users);
  }

  @Bean
  KnowledgeIndex knowledgeIndex(
      KnowledgeProperties properties,
      KnowledgeIngestor ingestor,
      KnowledgeChunkRepository repository,
      KnowledgeRetriever retriever) {
    return new KnowledgeIndex(properties, ingestor, repository, retriever);
  }

  /**
   * At startup: with Atlas retrieval, creates missing search indexes; then ingests when enabled and
   * loads what is stored into the retriever.
   */
  @Bean
  ApplicationRunner knowledgeStartup(
      KnowledgeIndex index,
      KnowledgeProperties properties,
      AtlasSearchProperties atlas,
      MongoTemplate mongo) {
    return args -> {
      if (properties.retriever() == KnowledgeProperties.Retriever.ATLAS) {
        new AtlasSearchIndexes(mongo, atlas).ensureQuietly();
      }
      index.prepareQuietly();
    };
  }
}
