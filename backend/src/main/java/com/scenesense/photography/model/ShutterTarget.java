package com.scenesense.photography.model;

/**
 * A blur intent's target shutter speed: about this slow for the effect. A guideline for the shutter
 * speed, never the shutter speed itself, which still comes from the camera's meter (ADR-0005).
 *
 * @param display e.g. "1/2 s"
 * @param kind what the blur is for
 */
public record ShutterTarget(String code, String display, Kind kind, String explanation) {

  public enum Kind {
    PANNING,
    FLOWING,
    NIGHT_LIGHTS
  }
}
