package com.scenesense.photography.model;

/**
 * Another way to shoot the same scene with the same intent (Balanced spec §6).
 *
 * @param settings e.g. "f/11 · 1/60 s · ISO 200", or the change in words without a meter reading
 * @param score the ranking score, 0–1, when ranked against a meter reading
 */
public record Alternative(
    String code, String title, String settings, String tradeOff, Double score) {}
