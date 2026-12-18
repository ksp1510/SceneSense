package com.scenesense.history;

/** How a saved recommendation turned out (PRD FR-09). */
public enum FeedbackOutcome {
  WORKED,
  TOO_BRIGHT,
  TOO_DARK,
  SUBJECT_BLURRY,
  BACKGROUND_NOT_BLURRED_ENOUGH,
  SUBJECT_OUT_OF_FOCUS,
  TOO_MUCH_NOISE
}
