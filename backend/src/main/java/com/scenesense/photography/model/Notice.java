package com.scenesense.photography.model;

/** A warning, an assumption or a piece of equipment advice, with a stable code. */
public record Notice(String code, String message) {

  public Notice {
    if (code == null || code.isBlank() || message == null || message.isBlank()) {
      throw new IllegalArgumentException("A notice needs a code and a message");
    }
  }
}
