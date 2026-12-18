package com.scenesense.catalogue;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.scenesense.support.AuthTestClient;
import com.scenesense.support.AuthTestClient.Session;
import com.scenesense.support.IntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.ResultActions;

/**
 * The catalogue API against the example catalogue (test data, application-test.yaml), with
 * unverified entries switched off as in production.
 */
class CatalogueIT extends IntegrationTest {

  private Session session;

  @BeforeEach
  void setUp() throws Exception {
    session = AuthTestClient.registerAndLogin(mvc, "catalogue@example.com");
  }

  private ResultActions getAs(String url) throws Exception {
    return mvc.perform(get(url).header(HttpHeaders.AUTHORIZATION, session.bearer()));
  }

  @Test
  void requiresSignIn() throws Exception {
    mvc.perform(get("/api/v1/cameras")).andExpect(status().isUnauthorized());
    mvc.perform(get("/api/v1/manufacturers")).andExpect(status().isUnauthorized());
  }

  @Test
  void listsTheSevenManufacturers() throws Exception {
    getAs("/api/v1/manufacturers")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$", hasSize(7)))
        .andExpect(jsonPath("$[0].id").value("CANON"))
        .andExpect(jsonPath("$[5].name").value("OM System"));
  }

  @Test
  void listsOnlyVerifiedBodiesAndFilters() throws Exception {
    getAs("/api/v1/cameras")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[*].id", not(hasItem("example-unverified-body"))))
        .andExpect(jsonPath("$[*].id", hasItem("example-compact")))
        .andExpect(jsonPath("$[0].manufacturerName").value("Canon"))
        .andExpect(jsonPath("$[0].verification.status").value("VERIFIED"));
    getAs("/api/v1/cameras?type=COMPACT")
        .andExpect(jsonPath("$[*].id", contains("example-compact")))
        .andExpect(jsonPath("$[0].builtInLensId").value("example-compact-lens"));
    mvc.perform(
            get("/api/v1/cameras")
                .param("q", "canon full-frame")
                .header(HttpHeaders.AUTHORIZATION, session.bearer()))
        .andExpect(jsonPath("$[*].id", contains("example-full-frame-body")));
    getAs("/api/v1/cameras?manufacturer=SONY").andExpect(jsonPath("$", hasSize(0)));
  }

  @Test
  void showsABodyWithItsSourcesAndUnstatedValuesAsNull() throws Exception {
    getAs("/api/v1/cameras/example-full-frame-body")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.iso.nativeMinimum").value(100.0))
        .andExpect(jsonPath("$.iso.source").value("spec"))
        .andExpect(jsonPath("$.mount.autoCrop[0].coverage").value("APS_C_CANON"))
        .andExpect(jsonPath("$.exposureModes.source").value("manual"))
        .andExpect(jsonPath("$.sources[*].key", containsInAnyOrder("manual", "spec")))
        .andExpect(
            jsonPath("$.sources[0].url")
                .value("https://example.com/example-full-frame-body-manual"))
        .andExpect(jsonPath("$.verification.verifiedOn").value("2026-12-18"))
        .andExpect(jsonPath("$.verification.verifiedBy").doesNotExist());
    getAs("/api/v1/cameras/example-sparse-body")
        .andExpect(jsonPath("$.shutter", nullValue()))
        .andExpect(jsonPath("$.iso.nativeMaximum", nullValue()));
  }

  @Test
  void anUnverifiedOrUnknownEntryIsNotFound() throws Exception {
    getAs("/api/v1/cameras/example-unverified-body")
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));
    getAs("/api/v1/lenses/example-unverified-prime").andExpect(status().isNotFound());
    getAs("/api/v1/cameras/nothing-here").andExpect(status().isNotFound());
  }

  @Test
  void listsLensesForABodyWithCropMode() throws Exception {
    getAs("/api/v1/lenses")
        .andExpect(
            jsonPath(
                "$[*].id", containsInAnyOrder("example-aps-c-zoom", "example-full-frame-zoom")));
    getAs("/api/v1/lenses?cameraId=example-full-frame-body")
        .andExpect(jsonPath("$[?(@.id == 'example-aps-c-zoom')].cropMode", contains(true)))
        .andExpect(jsonPath("$[?(@.id == 'example-full-frame-zoom')].cropMode", contains(false)));
    getAs("/api/v1/lenses?cameraId=example-sparse-body")
        .andExpect(jsonPath("$[*].id", contains("example-full-frame-zoom")));
    getAs("/api/v1/lenses?cameraId=example-compact")
        .andExpect(jsonPath("$[*].id", contains("example-compact-lens")));
    getAs("/api/v1/lenses/example-full-frame-zoom")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.optics.focalLengthMaximumMm").value(105.0))
        .andExpect(jsonPath("$.minimumAperture.tele").value(22.0))
        .andExpect(jsonPath("$.stabilisation.ratedStops").value(5.0));
  }

  @Test
  void rejectsBadQueries() throws Exception {
    getAs("/api/v1/lenses?cameraId=example-unverified-body")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.details[0].field").value("cameraId"));
    getAs("/api/v1/cameras?q=" + "x".repeat(81))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.details[0].field").value("q"));
    getAs("/api/v1/cameras?manufacturer=NOT_A_BRAND").andExpect(status().isBadRequest());
  }
}
