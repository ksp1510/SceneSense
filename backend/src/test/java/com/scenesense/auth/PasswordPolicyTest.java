package com.scenesense.auth;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.scenesense.common.error.ApiException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PasswordPolicyTest {

  @Test
  void acceptsALongPassphrase() {
    assertThatCode(() -> PasswordPolicy.check("correct horse battery", "a@example.com", "Ada"))
        .doesNotThrowAnyException();
  }

  @Test
  void countsUnicodeCodePointsNotUtf16Units() {
    // 12 emoji are 24 UTF-16 units but 12 code points: accepted at the minimum.
    String twelveEmoji = "📷🌄📷🌄📷🌄📷🌄📷🌄📷🌅";
    assertThatCode(() -> PasswordPolicy.check(twelveEmoji, "a@example.com", "Ada"))
        .doesNotThrowAnyException();
    // 11 emoji (22 UTF-16 units) are too short.
    assertThatThrownBy(() -> PasswordPolicy.check(twelveEmoji.substring(2), "a@example.com", "Ada"))
        .isInstanceOf(ApiException.class);
  }

  @ParameterizedTest
  @ValueSource(
      strings = {"elevenchars", "photographer@example.com", "PHOTOGRAPHER", "My Name Is Long"})
  void rejectsShortOrGuessablePasswords(String password) {
    assertThatThrownBy(
            () -> PasswordPolicy.check(password, "photographer@example.com", "my name is long"))
        .isInstanceOf(ApiException.class);
  }

  @Test
  void rejectsASingleRepeatedCharacter() {
    assertThatThrownBy(() -> PasswordPolicy.check("aaaaaaaaaaaaaa", "a@example.com", "Ada"))
        .isInstanceOf(ApiException.class);
  }

  @Test
  void rejectsMoreThanTheMaximum() {
    assertThatThrownBy(() -> PasswordPolicy.check("x1".repeat(65), "a@example.com", "Ada"))
        .isInstanceOf(ApiException.class);
  }
}
