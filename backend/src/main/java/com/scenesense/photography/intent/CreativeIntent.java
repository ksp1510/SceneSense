package com.scenesense.photography.intent;

/**
 * The canonical creative intents (PROJECT-INSTRUCTIONS §4; roadmap decision 1, 2026-12-17). An
 * intent is usable only when a versioned profile is configured for it ({@link IntentCatalog}).
 */
public enum CreativeIntent {
  BALANCED,
  BOKEH,
  MAXIMUM_SHARPNESS,
  FREEZE_MOTION,
  MOTION_BLUR,
  LOW_LIGHT,
  NATURAL_LANDSCAPE,
  PORTRAIT,
  WILDLIFE
}
