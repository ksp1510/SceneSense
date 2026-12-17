package com.scenesense.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.jayway.jsonpath.JsonPath;
import com.scenesense.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.TestPropertySource;

/** The API behind a reverse proxy on another host, such as Vercel in front of Render (ADR-0008). */
@TestPropertySource(
    properties = {
      "scenesense.web.trusted-proxy.secret=" + TrustedProxyIT.SECRET,
      "scenesense.rate-limit.enabled=true",
      "scenesense.rate-limit.register-per-ip.capacity=1"
    })
class TrustedProxyIT extends IntegrationTest {

  static final String SECRET = "test-proxy-secret-0123456789abcdefghij";
  private static final String SECRET_HEADER = "x-scenesense-proxy-secret";

  private MockHttpServletResponse register(String email, String secret, String clientIp)
      throws Exception {
    var request =
        post("/api/v1/auth/register")
            .contentType(MediaType.APPLICATION_JSON)
            .content(
                """
                {"email": "%s", "password": "a long enough password", "displayName": "Test"}
                """
                    .formatted(email));
    if (secret != null) {
      request.header(SECRET_HEADER, secret);
    }
    if (clientIp != null) {
      request.header("x-real-ip", clientIp);
    }
    return mvc.perform(request).andReturn().getResponse();
  }

  @Test
  void refusesApiRequestsWithoutTheSecret() throws Exception {
    for (String secret : new String[] {null, "wrong", SECRET + "x"}) {
      var response = register("nosecret@example.com", secret, "203.0.113.1");
      assertThat(response.getStatus()).isEqualTo(403);
      assertThat((String) JsonPath.read(response.getContentAsString(), "$.code"))
          .isEqualTo("ACCESS_DENIED");
    }
  }

  @Test
  void healthStaysOpenForThePlatform() throws Exception {
    assertThat(mvc.perform(get("/actuator/health/liveness")).andReturn().getResponse().getStatus())
        .isEqualTo(200);
  }

  @Test
  void perIpLimitsUseTheVisitorsAddressFromTheProxy() throws Exception {
    // Capacity 1 per IP: a second registration from the same visitor is limited...
    assertThat(register("first@example.com", SECRET, "203.0.113.10").getStatus()).isLessThan(300);
    assertThat(register("second@example.com", SECRET, "203.0.113.10").getStatus()).isEqualTo(429);
    // ...but another visitor behind the same proxy is not.
    assertThat(register("third@example.com", SECRET, "203.0.113.11").getStatus()).isLessThan(300);
  }
}
