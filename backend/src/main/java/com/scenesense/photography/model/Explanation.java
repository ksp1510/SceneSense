package com.scenesense.photography.model;

/** PRD FR-05: why, what to expect, what it costs, what to change if it doesn't work. */
public record Explanation(
    String reason, String expectedResult, String tradeOffs, String adjustment) {

  public Explanation {
    if (reason == null || reason.isBlank()) {
      throw new IllegalArgumentException("An explanation needs a reason");
    }
  }
}
