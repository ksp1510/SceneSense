package com.scenesense.config;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.scenesense.auth.AuthProperties;
import com.scenesense.common.web.WebProperties;
import com.scenesense.security.JwtProperties;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.util.unit.DataSize;

class ProductionSafetyCheckTest {

  private static JwtProperties jwt(boolean ephemeral, String key) {
    return new JwtProperties(
        "iss", Duration.ofMinutes(15), Duration.ofDays(14), key, key, ephemeral);
  }

  private static AuthProperties auth(boolean secure) {
    return new AuthProperties(true, new AuthProperties.Cookie("ss_rt", secure));
  }

  private static WebProperties web(boolean hsts) {
    return new WebProperties(DataSize.ofKilobytes(64), List.of(), hsts);
  }

  private static MockEnvironment env(String profile) {
    var env = new MockEnvironment();
    env.setActiveProfiles(profile);
    return env;
  }

  @Test
  void prodRejectsDevelopmentSettings() {
    var check = new ProductionSafetyCheck(env("prod"), jwt(true, null), auth(false), web(false));
    assertThatThrownBy(check::afterPropertiesSet)
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("allow-ephemeral-keys")
        .hasMessageContaining("JWT_PRIVATE_KEY")
        .hasMessageContaining("refresh-cookie.secure")
        .hasMessageContaining("hsts-enabled");
  }

  @Test
  void prodAcceptsSafeSettings() {
    var check = new ProductionSafetyCheck(env("prod"), jwt(false, "pem"), auth(true), web(true));
    assertThatCode(check::afterPropertiesSet).doesNotThrowAnyException();
  }

  @Test
  void otherProfilesAreNotChecked() {
    var check = new ProductionSafetyCheck(env("local"), jwt(true, null), auth(false), web(false));
    assertThatCode(check::afterPropertiesSet).doesNotThrowAnyException();
  }
}
