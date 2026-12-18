package com.scenesense.photography.model;

import com.scenesense.photography.intent.CreativeIntent;
import com.scenesense.photography.intent.Priorities;
import java.util.List;

/**
 * The engine's output. Records the engine, intent and heuristics versions that produced it, so it
 * stays interpretable after any of them change.
 *
 * @param priorities the intent's weights after the scene's adaptive rules
 * @param shutterTarget a blur intent's target shutter speed; null for other intents
 * @param meteredExposure the meter reading it was solved from; null without one
 * @param warnings shown before the settings; the first is the most important
 */
public record Recommendation(
    String engineVersion,
    CreativeIntent intent,
    int intentVersion,
    int heuristicsVersion,
    Priorities priorities,
    List<SettingRecommendation> settings,
    ShutterFloor shutterFloor,
    ShutterTarget shutterTarget,
    MeteredExposure meteredExposure,
    List<Notice> warnings,
    List<Notice> assumptions,
    List<Notice> equipmentAdvice,
    List<Alternative> alternatives) {

  public Recommendation {
    settings = List.copyOf(settings);
    warnings = List.copyOf(warnings);
    assumptions = List.copyOf(assumptions);
    equipmentAdvice = List.copyOf(equipmentAdvice);
    alternatives = List.copyOf(alternatives);
  }

  public SettingRecommendation setting(Setting setting) {
    return settings.stream()
        .filter(s -> s.setting() == setting)
        .findFirst()
        .orElseThrow(() -> new IllegalStateException("No " + setting + " in recommendation"));
  }
}
