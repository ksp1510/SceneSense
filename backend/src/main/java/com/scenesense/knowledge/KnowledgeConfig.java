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
  KnowledgeRetriever knowledgeRetriever(KnowledgeProperties properties) {
    if (properties.retriever() != KnowledgeProperties.Retriever.MEMORY) {
      throw new IllegalStateException(
          "KNOWLEDGE_RETRIEVER="
              + properties.retriever()
              + " isn't available yet (PHASE-6-PLAN step 6d)");
    }
    return new InMemoryKnowledgeRetriever(properties.minSimilarity());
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

  /** Ingests at startup when enabled, then loads what is stored into the retriever. */
  @Bean
  ApplicationRunner knowledgeStartup(KnowledgeIndex index) {
    return args -> index.prepareQuietly();
  }
}
