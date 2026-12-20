package com.scenesense.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.scenesense.auth.RefreshToken;
import com.scenesense.support.IntegrationTest;
import com.scenesense.users.User;
import org.junit.jupiter.api.Test;

class HealthIT extends IntegrationTest {

  @Test
  void livenessAndReadinessAreUpWithADatabase() throws Exception {
    mvc.perform(get("/actuator/health/liveness"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("UP"));
    mvc.perform(get("/actuator/health/readiness"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("UP"));
  }

  @Test
  void healthDetailsAreHiddenFromAnonymousCallers() throws Exception {
    mvc.perform(get("/actuator/health"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.components").doesNotExist());
  }

  @Test
  void infoExposesBuildInformation() throws Exception {
    mvc.perform(get("/actuator/info"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.build.artifact").value("scenesense-api"));
  }

  @Test
  void nonPublicActuatorEndpointsRequireAuthentication() throws Exception {
    mvc.perform(get("/actuator/env")).andExpect(status().isUnauthorized());
  }

  @Test
  void requiredIndexesExist() {
    var userIndexes = mongo.indexOps(User.class).getIndexInfo();
    assertThat(userIndexes)
        .anySatisfy(i -> {
          assertThat(i.getName()).isEqualTo("ux_users_email");
          assertThat(i.isUnique()).isTrue();
        });
    var tokenIndexes = mongo.indexOps(RefreshToken.class).getIndexInfo();
    assertThat(tokenIndexes)
        .anySatisfy(i -> {
          assertThat(i.getName()).isEqualTo("ux_refresh_tokens_token_hash");
          assertThat(i.isUnique()).isTrue();
        })
        .anySatisfy(i -> {
          assertThat(i.getName()).isEqualTo("ttl_refresh_tokens_expires_at");
          assertThat(i.getExpireAfter()).hasValueSatisfying(d -> assertThat(d).isZero());
        });
    assertThat(mongo.indexOps(com.scenesense.equipment.UserEquipment.class).getIndexInfo())
        .anySatisfy(i -> {
          assertThat(i.getName()).isEqualTo("ux_user_equipment_user_nickname");
          assertThat(i.isUnique()).isTrue();
        })
        .anySatisfy(i -> {
          assertThat(i.getName()).isEqualTo("ux_user_equipment_user_default");
          assertThat(i.isUnique()).isTrue();
          assertThat(i.getPartialFilterExpression()).contains("defaultKit");
        });
    assertThat(mongo.indexOps(com.scenesense.history.SavedRecommendation.class).getIndexInfo())
        .extracting(i -> i.getName())
        .contains(
            "ix_saved_recommendations_user_analysis", "ix_saved_recommendations_user_favourite");
    assertThat(mongo.indexOps(com.scenesense.knowledge.KnowledgeChunk.class).getIndexInfo())
        .extracting(i -> i.getName())
        .contains("ix_knowledge_chunks_guide");
  }
}
