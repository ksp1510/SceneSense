package com.scenesense.photography.intent;

/** The intent exists but has no configured profile yet. */
public class UnconfiguredIntentException extends RuntimeException {

  private final CreativeIntent intent;

  public UnconfiguredIntentException(CreativeIntent intent) {
    super(intent + " is not configured yet");
    this.intent = intent;
  }

  public CreativeIntent intent() {
    return intent;
  }
}
