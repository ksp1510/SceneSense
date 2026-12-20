package com.scenesense.config;

import com.scenesense.analysis.AiUsageRecord;
import com.scenesense.analysis.SceneAnalysis;
import com.scenesense.auth.RefreshToken;
import com.scenesense.equipment.UserEquipment;
import com.scenesense.history.SavedRecommendation;
import com.scenesense.knowledge.KnowledgeChunk;
import com.scenesense.users.User;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.index.PartialIndexFilter;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.stereotype.Component;

/**
 * Creates the indexes the application depends on. Automatic index creation from annotations is
 * disabled, so every index is declared here, in one place, and documented in DATABASE-SCHEMA.md.
 *
 * <p>Index creation is idempotent. If MongoDB is unreachable at startup, the application fails to
 * start: the unique index on {@code users.email} is a correctness requirement, not an optimisation.
 */
@Component
public class IndexInitializer implements ApplicationRunner {

  private static final Logger log = LoggerFactory.getLogger(IndexInitializer.class);

  private final MongoTemplate mongoTemplate;
  private final MongoProperties properties;

  public IndexInitializer(MongoTemplate mongoTemplate, MongoProperties properties) {
    this.mongoTemplate = mongoTemplate;
    this.properties = properties;
  }

  @Override
  public void run(ApplicationArguments args) {
    if (!properties.initializeIndexes()) {
      log.warn("MongoDB index initialisation is disabled (scenesense.mongodb.initialize-indexes)");
      return;
    }
    var users = mongoTemplate.indexOps(User.class);
    users.createIndex(new Index().on("email", Sort.Direction.ASC).unique().named("ux_users_email"));

    var tokens = mongoTemplate.indexOps(RefreshToken.class);
    tokens.createIndex(
        new Index()
            .on("tokenHash", Sort.Direction.ASC)
            .unique()
            .named("ux_refresh_tokens_token_hash"));
    tokens.createIndex(
        new Index().on("familyId", Sort.Direction.ASC).named("ix_refresh_tokens_family"));
    tokens.createIndex(
        new Index().on("userId", Sort.Direction.ASC).named("ix_refresh_tokens_user"));
    tokens.createIndex(
        new Index()
            .on("expiresAt", Sort.Direction.ASC)
            .expire(Duration.ZERO)
            .named("ttl_refresh_tokens_expires_at"));

    mongoTemplate
        .indexOps(SceneAnalysis.class)
        .createIndex(
            new Index()
                .on("userId", Sort.Direction.ASC)
                .on("createdAt", Sort.Direction.DESC)
                .named("ix_scene_analyses_user_created"));
    var aiUsage = mongoTemplate.indexOps(AiUsageRecord.class);
    aiUsage.createIndex(
        new Index()
            .on("userId", Sort.Direction.ASC)
            .on("createdAt", Sort.Direction.DESC)
            .named("ix_ai_usage_user_created"));
    aiUsage.createIndex(
        new Index().on("createdAt", Sort.Direction.DESC).named("ix_ai_usage_created"));
    var equipment = mongoTemplate.indexOps(UserEquipment.class);
    equipment.createIndex(
        new Index()
            .on("userId", Sort.Direction.ASC)
            .on("nicknameKey", Sort.Direction.ASC)
            .unique()
            .named("ux_user_equipment_user_nickname"));
    equipment.createIndex(
        new Index()
            .on("userId", Sort.Direction.ASC)
            .unique()
            .partial(PartialIndexFilter.of(Criteria.where("defaultKit").is(true)))
            .named("ux_user_equipment_user_default"));
    var savedRecommendations = mongoTemplate.indexOps(SavedRecommendation.class);
    savedRecommendations.createIndex(
        new Index()
            .on("userId", Sort.Direction.ASC)
            .on("sceneAnalysisId", Sort.Direction.ASC)
            .on("createdAt", Sort.Direction.DESC)
            .named("ix_saved_recommendations_user_analysis"));
    savedRecommendations.createIndex(
        new Index()
            .on("userId", Sort.Direction.ASC)
            .on("favourite", Sort.Direction.ASC)
            .on("createdAt", Sort.Direction.DESC)
            .named("ix_saved_recommendations_user_favourite"));
    mongoTemplate
        .indexOps(KnowledgeChunk.class)
        .createIndex(
            new Index()
                .on("guideSlug", Sort.Direction.ASC)
                .on("anchor", Sort.Direction.ASC)
                .named("ix_knowledge_chunks_guide"));
    log.info("MongoDB indexes verified");
  }
}
