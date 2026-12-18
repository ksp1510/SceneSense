package com.scenesense.photography.catalogue;

/** Validation for catalogue data: a bad entry stops the application at startup. */
final class Check {

  private Check() {}

  static void require(boolean condition, String message) {
    if (!condition) {
      throw new IllegalArgumentException(message);
    }
  }

  static boolean present(String value) {
    return value != null && !value.isBlank();
  }
}
