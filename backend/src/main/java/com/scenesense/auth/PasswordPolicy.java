package com.scenesense.auth;

import com.scenesense.common.error.ApiException;
import java.util.Locale;

/**
 * Registration password rules, following NIST SP 800-63B: a length range, no composition rules, and
 * a check against obviously guessable values. Length is counted in Unicode code points.
 */
public final class PasswordPolicy {

  public static final int MIN_LENGTH = 12;
  public static final int MAX_LENGTH = 128;

  private PasswordPolicy() {}

  public static void check(String password, String normalisedEmail, String displayName) {
    int length = password.codePointCount(0, password.length());
    if (length < MIN_LENGTH || length > MAX_LENGTH) {
      throw ApiException.validation(
          "password", "Password must be " + MIN_LENGTH + " to " + MAX_LENGTH + " characters.");
    }
    if (password.isBlank()) {
      throw ApiException.validation("password", "Password cannot be only spaces.");
    }
    String lower = password.toLowerCase(Locale.ROOT);
    String localPart = normalisedEmail.substring(0, Math.max(0, normalisedEmail.indexOf('@')));
    if (lower.equals(normalisedEmail)
        || (!localPart.isEmpty() && lower.equals(localPart))
        || lower.equals(displayName.strip().toLowerCase(Locale.ROOT))) {
      throw ApiException.validation(
          "password", "Password must not be your email address or display name.");
    }
    if (password.codePoints().distinct().count() == 1) {
      throw ApiException.validation("password", "Password must not repeat a single character.");
    }
  }
}
