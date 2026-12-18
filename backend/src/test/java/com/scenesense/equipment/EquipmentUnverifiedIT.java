package com.scenesense.equipment;

import static com.scenesense.equipment.EquipmentTestSupport.catalogueCamera;
import static com.scenesense.equipment.EquipmentTestSupport.catalogueLens;
import static com.scenesense.equipment.EquipmentTestSupport.kit;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.scenesense.support.AuthTestClient;
import com.scenesense.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

/** Where unverified entries are shown (local review), kits can use them, marked as such (S4). */
@TestPropertySource(properties = "scenesense.catalogue.show-unverified=true")
class EquipmentUnverifiedIT extends IntegrationTest {

  @Test
  void savesAndUsesAnUnverifiedEntryMarkedAsSuch() throws Exception {
    var api = new EquipmentTestSupport(mvc);
    var session = AuthTestClient.registerAndLogin(mvc, "reviewer@example.com");
    String id =
        api.createId(
            session,
            kit(
                "Review kit",
                catalogueCamera("example-full-frame-body"),
                catalogueLens("example-unverified-prime")));
    api.get(session, "/api/v1/equipment/" + id)
        .andExpect(jsonPath("$.lenses[0].available").value(true))
        .andExpect(jsonPath("$.lenses[0].source").value("MANUFACTURER_UNVERIFIED"));

    String analysis = EquipmentTestSupport.storeAnalysis(mongo, session.userId());
    api.recommend(session, analysis, "{\"savedEquipmentId\": \"" + id + "\"}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.equipment.lensSource").value("MANUFACTURER_UNVERIFIED"))
        .andExpect(
            jsonPath(
                "$.assumptions[*].code", org.hamcrest.Matchers.hasItem("UNVERIFIED_EQUIPMENT")));
  }
}
