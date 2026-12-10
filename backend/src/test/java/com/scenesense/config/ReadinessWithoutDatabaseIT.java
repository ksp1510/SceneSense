package com.scenesense.config;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/**
 * With MongoDB unreachable, the instance reports not-ready (take it out of the load balancer) but
 * stays live (do not restart it). Index initialisation is switched off so the context can start.
 */
@SpringBootTest(
    properties = {
      "spring.mongodb.uri=mongodb://127.0.0.1:1/?serverSelectionTimeoutMS=300&connectTimeoutMS=300",
      "scenesense.mongodb.initialize-indexes=false"
    })
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ReadinessWithoutDatabaseIT {

  @Autowired MockMvc mvc;

  @Test
  void readinessIsDownButLivenessIsUp() throws Exception {
    mvc.perform(get("/actuator/health/readiness"))
        .andExpect(status().isServiceUnavailable())
        .andExpect(jsonPath("$.status").value("DOWN"));
    mvc.perform(get("/actuator/health/liveness"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("UP"));
  }
}
