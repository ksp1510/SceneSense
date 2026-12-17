package com.scenesense.common.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class TrustedProxyFilterTest {

  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      value = {
        "203.0.113.7|203.0.113.7",
        " 203.0.113.7 |203.0.113.7",
        "203.0.113.7, 10.0.0.1|203.0.113.7",
        "2001:db8::1|2001:db8:0:0:0:0:0:1",
        "0.0.0.0|0.0.0.0"
      })
  void takesTheFirstValidAddress(String header, String expected) {
    assertThat(TrustedProxyFilter.clientIp(header)).isEqualTo(expected);
  }

  @ParameterizedTest
  @NullSource
  @ValueSource(
      strings = {
        "",
        "unknown",
        "example.com",
        "256.1.1.1",
        "1.2.3",
        "1.2.3.4.5",
        "01.2.3.4x",
        "::g"
      })
  void ignoresAnythingThatIsNotAnIpLiteral(String header) {
    assertThat(TrustedProxyFilter.clientIp(header)).isNull();
  }

  @Test
  void propertiesRequireALongSecretAndNeverShowIt() {
    assertThatThrownBy(() -> new TrustedProxyProperties("short", "h", "x-real-ip"))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageNotContaining("short");
    var props = new TrustedProxyProperties("s".repeat(40), "h", "x-real-ip");
    assertThat(props.enabled()).isTrue();
    assertThat(props.toString()).doesNotContain("sss");
    assertThat(new TrustedProxyProperties(null, "h", "x-real-ip").enabled()).isFalse();
  }
}
