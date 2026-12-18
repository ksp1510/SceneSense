package com.scenesense.equipment;

import static com.scenesense.equipment.EquipmentTestSupport.USER_CAMERA;
import static com.scenesense.equipment.EquipmentTestSupport.USER_LENS;
import static com.scenesense.equipment.EquipmentTestSupport.catalogueCamera;
import static com.scenesense.equipment.EquipmentTestSupport.catalogueLens;
import static com.scenesense.equipment.EquipmentTestSupport.kit;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.scenesense.equipment.UserEquipment.CameraPart;
import com.scenesense.equipment.UserEquipment.LensPart;
import com.scenesense.support.AuthTestClient;
import com.scenesense.support.AuthTestClient.Session;
import com.scenesense.support.IntegrationTest;
import java.time.Instant;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;

/** Saved equipment end to end (PHASE-4-PLAN §14.2), with the example catalogue (test data). */
class EquipmentIT extends IntegrationTest {

  private static final String FULL_FRAME_KIT =
      kit(
          "Travel kit",
          catalogueCamera("example-full-frame-body"),
          catalogueLens("example-full-frame-zoom"),
          catalogueLens("example-aps-c-zoom"),
          USER_LENS);

  private EquipmentTestSupport api;
  private Session session;

  @BeforeEach
  void setUp() throws Exception {
    api = new EquipmentTestSupport(mvc);
    session = AuthTestClient.registerAndLogin(mvc, "owner@example.com");
  }

  @Test
  void savesAKitAndDescribesEachPart() throws Exception {
    api.create(session, FULL_FRAME_KIT)
        .andExpect(status().isCreated())
        .andExpect(
            header().string("Location", org.hamcrest.Matchers.startsWith("/api/v1/equipment/")))
        .andExpect(jsonPath("$.nickname").value("Travel kit"))
        // The first kit is the default.
        .andExpect(jsonPath("$.isDefault").value(true))
        .andExpect(jsonPath("$.catalogueVersionAtSave").value(1))
        .andExpect(jsonPath("$.camera.catalogueId").value("example-full-frame-body"))
        .andExpect(jsonPath("$.camera.source").value("MANUFACTURER_VERIFIED"))
        .andExpect(jsonPath("$.camera.available").value(true))
        .andExpect(jsonPath("$.lenses", hasSize(3)))
        .andExpect(jsonPath("$.lenses[0].index").value(0))
        .andExpect(jsonPath("$.lenses[0].cropMode").value(false))
        .andExpect(jsonPath("$.lenses[1].cropMode").value(true))
        .andExpect(jsonPath("$.lenses[2].source").value("USER_INPUT"))
        .andExpect(jsonPath("$.lenses[2].name").value("Old prime"))
        .andExpect(jsonPath("$.lenses[2].focalLengthMinimumMm").value(50.0))
        .andExpect(jsonPath("$.lenses[2].focalLengthMaximumMm").value(50.0))
        .andExpect(jsonPath("$.lenses[0].focalLengthMaximumMm").isNumber())
        .andExpect(jsonPath("$.lenses[2].userEntered.focalLengthMinimumMm").value(50.0))
        .andExpect(jsonPath("$.lenses[*].available", everyItem(org.hamcrest.Matchers.is(true))));

    api.get(session, "/api/v1/equipment")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$", hasSize(1)))
        .andExpect(jsonPath("$[0].nickname").value("Travel kit"));
  }

  @Test
  void aKitReadBackCanBeSavedUnchanged() throws Exception {
    String created =
        api.create(session, kit("Described", EquipmentTestSupport.USER_CAMERA, USER_LENS))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
    String id = com.jayway.jsonpath.JsonPath.read(created, "$.id");
    // The values the user entered come back as sent, with nothing added.
    api.get(session, "/api/v1/equipment/" + id)
        .andExpect(jsonPath("$.camera.userEntered.isoRangeValid").doesNotExist())
        .andExpect(jsonPath("$.lenses[0].userEntered.focalRangeValid").doesNotExist())
        .andExpect(jsonPath("$.lenses[0].userEntered.minimumApertureValid").doesNotExist())
        .andExpect(jsonPath("$.camera.userEntered", org.hamcrest.Matchers.aMapWithSize(13)))
        .andExpect(jsonPath("$.lenses[0].userEntered", org.hamcrest.Matchers.aMapWithSize(7)));
    // Nor are the checks stored.
    org.bson.Document stored =
        mongo.getCollection("user_equipment").find(new org.bson.Document()).first();
    assertThat(
            stored
                .get("camera", org.bson.Document.class)
                .get("userEntered", org.bson.Document.class))
        .doesNotContainKey("isoRangeValid");

    // The edit flow: send the camera and lenses back as read.
    var json = tools.jackson.databind.json.JsonMapper.builder().build().readTree(created);
    String body =
        "{\"nickname\": \"Described\", \"camera\": "
            + json.get("camera")
            + ", \"lenses\": "
            + json.get("lenses")
            + "}";
    api.put(session, "/api/v1/equipment/" + id, body)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.camera.userEntered.isoMaximum").value(51200.0))
        .andExpect(jsonPath("$.lenses[0].userEntered.name").value("Old prime"));
  }

  @Test
  void signInIsRequired() throws Exception {
    mvc.perform(
            org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(
                "/api/v1/equipment"))
        .andExpect(status().isUnauthorized());
    mvc.perform(
            org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(
                    "/api/v1/equipment")
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(FULL_FRAME_KIT))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void theDatabaseRefusesASecondDefaultOrADuplicateNickname() {
    mongo.insert(stored("One", "one", true));
    org.assertj.core.api.Assertions.assertThatThrownBy(
            () -> mongo.insert(stored("Two", "two", true)))
        .isInstanceOf(org.springframework.dao.DuplicateKeyException.class);
    org.assertj.core.api.Assertions.assertThatThrownBy(
            () -> mongo.insert(stored("ONE", "one", false)))
        .isInstanceOf(org.springframework.dao.DuplicateKeyException.class);
    // Kits that aren't the default don't collide.
    mongo.insert(stored("Three", "three", false));
    mongo.insert(stored("Four", "four", false));
  }

  private UserEquipment stored(String nickname, String key, boolean isDefault) {
    return new UserEquipment(
        null,
        session.userId(),
        nickname,
        key,
        new CameraPart("example-full-frame-body", null),
        List.of(new LensPart("example-full-frame-zoom", null)),
        isDefault,
        1,
        Instant.now(),
        Instant.now());
  }

  @Test
  void keepsAtMostOneDefault() throws Exception {
    String first = api.createId(session, FULL_FRAME_KIT);
    String second =
        api.createId(
            session,
            kit(
                "Second",
                catalogueCamera("example-aps-c-body"),
                catalogueLens("example-aps-c-zoom")));
    api.get(session, "/api/v1/equipment/" + second).andExpect(jsonPath("$.isDefault").value(false));

    api.put(session, "/api/v1/equipment/" + second + "/default", null)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.isDefault").value(true));
    api.get(session, "/api/v1/equipment/" + first).andExpect(jsonPath("$.isDefault").value(false));

    // A new kit asked to be the default takes it over.
    String third =
        api.createId(
            session,
            "{\"nickname\": \"Third\", \"camera\": "
                + catalogueCamera("example-compact")
                + ", \"lenses\": ["
                + catalogueLens("example-compact-lens")
                + "], \"isDefault\": true}");
    api.get(session, "/api/v1/equipment/" + third).andExpect(jsonPath("$.isDefault").value(true));
    assertThat(
            mongo.count(
                new Query(Criteria.where("userId").is(session.userId()).and("defaultKit").is(true)),
                UserEquipment.class))
        .isEqualTo(1);
  }

  @Test
  void replacesAndDeletesAKit() throws Exception {
    String id = api.createId(session, FULL_FRAME_KIT);
    String createdAt =
        com.jayway.jsonpath.JsonPath.read(
            api.get(session, "/api/v1/equipment/" + id)
                .andReturn()
                .getResponse()
                .getContentAsString(),
            "$.createdAt");

    api.put(
            session,
            "/api/v1/equipment/" + id,
            kit("Renamed", catalogueCamera("example-full-frame-body"), USER_LENS))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.nickname").value("Renamed"))
        .andExpect(jsonPath("$.lenses", hasSize(1)))
        // Not asked about: it stays the default.
        .andExpect(jsonPath("$.isDefault").value(true))
        .andExpect(jsonPath("$.createdAt").value(createdAt));

    api.delete(session, "/api/v1/equipment/" + id).andExpect(status().isNoContent());
    api.get(session, "/api/v1/equipment/" + id).andExpect(status().isNotFound());
    api.delete(session, "/api/v1/equipment/" + id).andExpect(status().isNotFound());
  }

  @Test
  void anotherUsersKitIsNotFound() throws Exception {
    String id = api.createId(session, FULL_FRAME_KIT);
    Session other = AuthTestClient.registerAndLogin(mvc, "other@example.com");
    String path = "/api/v1/equipment/" + id;

    api.get(other, path).andExpect(status().isNotFound());
    api.put(other, path, FULL_FRAME_KIT).andExpect(status().isNotFound());
    api.put(other, path + "/default", null).andExpect(status().isNotFound());
    api.delete(other, path).andExpect(status().isNotFound());
    api.get(other, "/api/v1/equipment").andExpect(jsonPath("$", hasSize(0)));

    String analysis = EquipmentTestSupport.storeAnalysis(mongo, other.userId());
    api.recommend(other, analysis, "{\"savedEquipmentId\": \"" + id + "\"}")
        .andExpect(status().isNotFound());
    // Still there for its owner.
    api.get(session, path).andExpect(status().isOk());
  }

  @Test
  void checksEveryLensAgainstTheCamera() throws Exception {
    // A built-in lens on another body.
    api.create(
            session,
            kit(
                "A",
                catalogueCamera("example-full-frame-body"),
                catalogueLens("example-compact-lens")))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.details[0].field").value("lenses[0]"));
    // A camera with a built-in lens takes no other lens.
    api.create(session, kit("B", catalogueCamera("example-compact"), USER_LENS))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.details[0].field").value("lenses[0]"));
    // A catalogue lens can't be checked against a described camera.
    api.create(session, kit("C", USER_CAMERA, catalogueLens("example-full-frame-zoom")))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.details[0].field").value("lenses[0]"));
    api.create(session, kit("D", catalogueCamera("no-such-body"), USER_LENS))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.details[0].field").value("camera"));
    // Unverified entries aren't offered here (D4).
    api.create(
            session,
            kit(
                "E",
                catalogueCamera("example-full-frame-body"),
                catalogueLens("example-unverified-prime")))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.details[0].field").value("lenses[0]"));
    api.create(
            session,
            kit(
                "F",
                catalogueCamera("example-full-frame-body"),
                catalogueLens("example-full-frame-zoom"),
                catalogueLens("example-full-frame-zoom")))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.details[0].field").value("lenses[1]"));
    api.get(session, "/api/v1/equipment").andExpect(jsonPath("$", hasSize(0)));
  }

  @Test
  void rejectsMalformedKits() throws Exception {
    api.create(
            session,
            kit(
                "Both",
                "{\"catalogueId\": \"example-full-frame-body\", \"userEntered\": "
                    + USER_CAMERA
                        .replaceFirst("\\{\"userEntered\": ", "")
                        .replaceFirst("}\\s*$", "")
                    + "}",
                USER_LENS))
        .andExpect(status().isBadRequest());
    api.create(session, kit("No lens", catalogueCamera("example-full-frame-body")))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.details[0].field").value("lenses"));
    api.create(session, kit(" ", catalogueCamera("example-full-frame-body"), USER_LENS))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.details[0].field").value("nickname"));
    api.create(session, kit("x".repeat(41), catalogueCamera("example-full-frame-body"), USER_LENS))
        .andExpect(status().isBadRequest());
  }

  @Test
  void nicknamesAreUniquePerUserIgnoringCase() throws Exception {
    api.createId(session, FULL_FRAME_KIT);
    api.create(session, kit("travel KIT", catalogueCamera("example-aps-c-body"), USER_LENS))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("CONFLICT"));
    // Another user can use the same name.
    Session other = AuthTestClient.registerAndLogin(mvc, "other@example.com");
    api.create(other, FULL_FRAME_KIT).andExpect(status().isCreated());
  }

  @Test
  void limitsKitsAndLenses() throws Exception {
    String[] lenses = IntStream.range(0, 11).mapToObj(i -> USER_LENS).toArray(String[]::new);
    api.create(session, kit("Many lenses", catalogueCamera("example-full-frame-body"), lenses))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.details[0].field").value("lenses"));

    for (int i = 0; i < 10; i++) {
      api.create(session, kit("Kit " + i, catalogueCamera("example-full-frame-body"), USER_LENS))
          .andExpect(status().isCreated());
    }
    api.create(session, kit("Kit 10", catalogueCamera("example-full-frame-body"), USER_LENS))
        .andExpect(status().isConflict());
  }

  @Test
  void recommendsForASavedKitLens() throws Exception {
    String id = api.createId(session, FULL_FRAME_KIT);
    String analysis = EquipmentTestSupport.storeAnalysis(mongo, session.userId());

    // A described lens on a catalogue body.
    api.recommend(session, analysis, "{\"savedEquipmentId\": \"" + id + "\", \"lensIndex\": 2}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.equipment.savedEquipmentId").value(id))
        .andExpect(jsonPath("$.equipment.lensIndex").value(2))
        .andExpect(jsonPath("$.equipment.cameraSource").value("MANUFACTURER_VERIFIED"))
        .andExpect(jsonPath("$.equipment.lensSource").value("USER_INPUT"))
        .andExpect(jsonPath("$.equipment.lensName").value("Old prime"))
        .andExpect(
            jsonPath("$.settings[?(@.setting == 'SHOOTING_MODE')].manufacturerTerm.name")
                .value(hasItem(org.hamcrest.Matchers.oneOf("P", "Av", "Tv", "M"))));

    // No lens named: the kit's first.
    api.recommend(session, analysis, "{\"savedEquipmentId\": \"" + id + "\"}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.equipment.lensIndex").value(0))
        .andExpect(jsonPath("$.equipment.lensSource").value("MANUFACTURER_VERIFIED"));

    // A crop lens: the catalogue pairing's notice comes through.
    api.recommend(session, analysis, "{\"savedEquipmentId\": \"" + id + "\", \"lensIndex\": 1}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.assumptions[*].code", hasItem("CROP_MODE")));

    api.recommend(session, analysis, "{\"savedEquipmentId\": \"" + id + "\", \"lensIndex\": 3}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.details[0].field").value("equipment.lensIndex"));
    api.recommend(session, analysis, "{\"savedEquipmentId\": \"000000000000000000000000\"}")
        .andExpect(status().isNotFound());
  }

  @Test
  void recommendsForACatalogueCameraAndLens() throws Exception {
    String analysis = EquipmentTestSupport.storeAnalysis(mongo, session.userId());
    api.recommend(
            session,
            analysis,
            "{\"cameraId\": \"example-full-frame-body\", \"lensId\": \"example-full-frame-zoom\"}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.equipment.cameraId").value("example-full-frame-body"))
        .andExpect(jsonPath("$.equipment.lensId").value("example-full-frame-zoom"))
        .andExpect(jsonPath("$.equipment.savedEquipmentId").value(nullValue()))
        .andExpect(jsonPath("$.equipment.cameraSource").value("MANUFACTURER_VERIFIED"))
        .andExpect(
            jsonPath(
                "$.settings[?(@.setting == 'APERTURE')].evidence[*]", hasItem("EQUIPMENT_SPEC")))
        .andExpect(jsonPath("$.assumptions[*].code", not(hasItem("GENERIC_EQUIPMENT"))));

    // The manufacturer's names come with the named settings, never with the others.
    String body =
        api.recommend(
                session,
                analysis,
                "{\"cameraId\": \"example-full-frame-body\", \"lensId\": \"example-full-frame-zoom\"}")
            .andReturn()
            .getResponse()
            .getContentAsString();
    var settings = tools.jackson.databind.json.JsonMapper.shared().readTree(body).get("settings");
    java.util.Map<String, String> expected =
        java.util.Map.of(
            "PROGRAM", "P", "APERTURE_PRIORITY", "Av", "SHUTTER_PRIORITY", "Tv", "MANUAL", "M");
    for (var setting : settings) {
      var term = setting.get("manufacturerTerm");
      switch (setting.get("setting").asString()) {
        case "SHOOTING_MODE" -> {
          org.assertj.core.api.Assertions.assertThat(term.get("name").asString())
              .isEqualTo(expected.get(setting.get("value").asString()));
          org.assertj.core.api.Assertions.assertThat(term.get("sourceUrl").asString())
              .isEqualTo("https://example.com/manual");
          org.assertj.core.api.Assertions.assertThat(term.get("verification").asString())
              .isEqualTo("VERIFIED");
        }
        case "APERTURE", "ISO", "SHUTTER_SPEED", "WHITE_BALANCE", "FOCUS_AREA" ->
            org.assertj.core.api.Assertions.assertThat(term.isNull()).isTrue();
        default -> {}
      }
    }

    api.recommend(
            session,
            analysis,
            "{\"cameraId\": \"example-full-frame-body\", \"lensId\": \"example-compact-lens\"}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.details[0].field").value("equipment.lensId"));
    api.recommend(session, analysis, "{\"cameraId\": \"example-full-frame-body\"}")
        .andExpect(status().isBadRequest());
    api.recommend(
            session,
            analysis,
            "{\"genericProfileId\": \"aps-c-kit-zoom\", \"cameraId\": \"example-full-frame-body\","
                + " \"lensId\": \"example-full-frame-zoom\"}")
        .andExpect(status().isBadRequest());
    api.recommend(session, analysis, "{\"genericProfileId\": \"aps-c-kit-zoom\", \"lensIndex\": 1}")
        .andExpect(status().isBadRequest());
  }

  @Test
  void aKitWhoseEntryIsHiddenStillLoadsButCannotBeUsed() throws Exception {
    // Saved where unverified entries were shown; this server doesn't show them (S4).
    UserEquipment saved =
        mongo.insert(
            new UserEquipment(
                null,
                session.userId(),
                "Review kit",
                "review kit",
                new CameraPart("example-full-frame-body", null),
                List.of(new LensPart("example-unverified-prime", null)),
                true,
                1,
                Instant.now(),
                Instant.now()));
    api.get(session, "/api/v1/equipment/" + saved.id())
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.camera.available").value(true))
        .andExpect(jsonPath("$.lenses[0].available").value(false))
        .andExpect(jsonPath("$.lenses[0].name").value(nullValue()))
        .andExpect(jsonPath("$.lenses[0].source").value(nullValue()))
        .andExpect(jsonPath("$.lenses[0].focalLengthMinimumMm").value(nullValue()));

    String analysis = EquipmentTestSupport.storeAnalysis(mongo, session.userId());
    api.recommend(session, analysis, "{\"savedEquipmentId\": \"" + saved.id() + "\"}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.details[0].field").value("equipment.lensIndex"));
  }
}
