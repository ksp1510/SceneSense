package com.scenesense.users;

import java.text.Normalizer;
import java.util.Locale;

public final class EmailAddresses {

  private EmailAddresses() {}

  /**
   * The form in which emails are stored and compared: Unicode NFC, trimmed, lower case. The whole
   * address is lower-cased; mailbox case-sensitivity is not relied on by any real provider.
   */
  public static String normalise(String email) {
    return Normalizer.normalize(email.strip(), Normalizer.Form.NFC).toLowerCase(Locale.ROOT);
  }
}
