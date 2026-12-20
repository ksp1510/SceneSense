package com.scenesense.support;

import com.scenesense.analysis.AiUsageRecord;
import com.scenesense.analysis.SceneAnalysis;
import com.scenesense.auth.RefreshToken;
import com.scenesense.users.User;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.mongodb.MongoDBContainer;

/**
 * Base class for tests that need the full application and a real MongoDB.
 *
 * <p>MongoDB comes from {@code SCENESENSE_TEST_MONGODB_URI} when set (for machines without Docker),
 * otherwise from a Testcontainers {@code mongo:8.0} container shared by all tests.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public abstract class IntegrationTest {

  private static final String EXTERNAL_URI = System.getenv("SCENESENSE_TEST_MONGODB_URI");
  private static MongoDBContainer container;

  @Autowired protected MockMvc mvc;
  @Autowired protected MongoTemplate mongo;

  @DynamicPropertySource
  static void mongoProperties(DynamicPropertyRegistry registry) {
    registry.add("spring.mongodb.uri", IntegrationTest::mongoUri);
    registry.add("spring.mongodb.database", () -> "scenesense_test");
  }

  private static synchronized String mongoUri() {
    if (EXTERNAL_URI != null && !EXTERNAL_URI.isBlank()) {
      return EXTERNAL_URI;
    }
    if (container == null) {
      container = new MongoDBContainer("mongo:8.0");
      container.start();
    }
    return container.getReplicaSetUrl();
  }

  @BeforeEach
  void cleanDatabase() {
    mongo.remove(new org.springframework.data.mongodb.core.query.Query(), User.class);
    mongo.remove(new org.springframework.data.mongodb.core.query.Query(), RefreshToken.class);
    mongo.remove(new org.springframework.data.mongodb.core.query.Query(), SceneAnalysis.class);
    mongo.remove(new org.springframework.data.mongodb.core.query.Query(), AiUsageRecord.class);
    mongo.remove(
        new org.springframework.data.mongodb.core.query.Query(),
        com.scenesense.equipment.UserEquipment.class);
    mongo.remove(
        new org.springframework.data.mongodb.core.query.Query(),
        com.scenesense.history.SavedRecommendation.class);
    mongo.remove(
        new org.springframework.data.mongodb.core.query.Query(),
        com.scenesense.knowledge.KnowledgeChunk.class);
  }
}
