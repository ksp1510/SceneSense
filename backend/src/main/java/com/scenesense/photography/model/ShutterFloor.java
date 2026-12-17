package com.scenesense.photography.model;

/**
 * The slowest shutter speed that still avoids blur. A constraint on the shutter speed, never the
 * shutter speed itself.
 *
 * @param display e.g. "1/250 s"
 * @param cause what sets it
 * @param handheldOnly true when only camera shake sets it, so a tripod removes it
 * @param tripodLimit with {@code handheldOnly}, the slowest speed the subject allows even on a
 *     tripod (a still person, stars), e.g. "1/60 s"; null when a tripod removes every limit
 */
public record ShutterFloor(
    String code,
    String display,
    Cause cause,
    boolean handheldOnly,
    String tripodLimit,
    String explanation) {

  public enum Cause {
    SUBJECT_MOTION,
    CAMERA_SHAKE
  }
}
