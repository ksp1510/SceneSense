package com.scenesense.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import com.scenesense.support.AuthTestClient;
import com.scenesense.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.TestPropertySource;

@TestPropertySource(
    properties = {
      "scenesense.rate-limit.enabled=true",
      "scenesense.rate-limit.login-per-email.capacity=3"
    })
class RateLimitIT extends IntegrationTest {

  @Test
  void repeatedFailedLoginsForOneEmailAreRateLimited() throws Exception {
    for (int i = 0; i < 3; i++) {
      assertThat(AuthTestClient.login(mvc, "victim@example.com", "wrong password!!").getStatus())
          .isEqualTo(401);
    }
    var limited = AuthTestClient.login(mvc, "VICTIM@example.com", "wrong password!!");
    assertThat(limited.getStatus()).isEqualTo(429);
    assertThat((String) JsonPath.read(limited.getContentAsString(), "$.code"))
        .isEqualTo("RATE_LIMITED");
    assertThat(Long.parseLong(limited.getHeader(HttpHeaders.RETRY_AFTER))).isPositive();
  }
}
