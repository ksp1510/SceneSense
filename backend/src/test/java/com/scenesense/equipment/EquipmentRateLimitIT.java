package com.scenesense.equipment;

import static com.scenesense.equipment.EquipmentTestSupport.USER_LENS;
import static com.scenesense.equipment.EquipmentTestSupport.catalogueCamera;
import static com.scenesense.equipment.EquipmentTestSupport.kit;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.scenesense.support.AuthTestClient;
import com.scenesense.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

@TestPropertySource(
    properties = {
      "scenesense.rate-limit.enabled=true",
      "scenesense.equipment.writes-per-user.capacity=2"
    })
class EquipmentRateLimitIT extends IntegrationTest {

  @Test
  void eachUserHasTheirOwnWriteAllowance() throws Exception {
    var api = new EquipmentTestSupport(mvc);
    var first = AuthTestClient.registerAndLogin(mvc, "first@example.com");
    var second = AuthTestClient.registerAndLogin(mvc, "second@example.com");
    String body = kit("Kit", catalogueCamera("example-full-frame-body"), USER_LENS);

    String id = api.createId(first, body);
    api.delete(first, "/api/v1/equipment/" + id).andExpect(status().isNoContent());
    api.create(first, body)
        .andExpect(status().isTooManyRequests())
        .andExpect(header().exists("Retry-After"))
        .andExpect(jsonPath("$.code").value("RATE_LIMITED"));
    // Reading isn't limited, and other users are independent.
    api.get(first, "/api/v1/equipment").andExpect(status().isOk());
    api.create(second, body).andExpect(status().isCreated());
  }
}
