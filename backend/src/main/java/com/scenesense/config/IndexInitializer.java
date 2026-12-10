package com.scenesense.config;

import com.scenesense.auth.RefreshToken;
import com.scenesense.users.User;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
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
    log.info("MongoDB indexes verified");
  }
}
