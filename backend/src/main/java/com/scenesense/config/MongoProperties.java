package com.scenesense.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * SceneSense-specific MongoDB settings. Connection settings use Spring Boot's own {@code
 * spring.mongodb.*} properties.
 *
 * @param initializeIndexes create the required indexes at startup. Disable only in tests that run
 *     without a database.
 */
@ConfigurationProperties("scenesense.mongodb")
public record MongoProperties(Boolean initializeIndexes) {

  public MongoProperties {
    if (initializeIndexes == null) {
      initializeIndexes = Boolean.TRUE;
    }
  }
}
