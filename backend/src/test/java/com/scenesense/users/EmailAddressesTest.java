package com.scenesense.users;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class EmailAddressesTest {

  @Test
  void trimsAndLowerCases() {
    assertThat(EmailAddresses.normalise("  Ada.Lovelace@Example.COM "))
        .isEqualTo("ada.lovelace@example.com");
  }

  @Test
  void normalisesUnicodeToNfc() {
    String decomposed = "josé@example.com";
    String composed = "josé@example.com";
    assertThat(EmailAddresses.normalise(decomposed)).isEqualTo(composed);
  }

  @Test
  void lowerCasingIsLocaleIndependent() {
    var previous = java.util.Locale.getDefault();
    try {
      java.util.Locale.setDefault(java.util.Locale.forLanguageTag("tr"));
      assertThat(EmailAddresses.normalise("TITLE@EXAMPLE.COM")).isEqualTo("title@example.com");
    } finally {
      java.util.Locale.setDefault(previous);
    }
  }
}
