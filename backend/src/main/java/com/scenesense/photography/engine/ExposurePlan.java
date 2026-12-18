package com.scenesense.photography.engine;

import com.scenesense.photography.exposure.Stop;
import com.scenesense.photography.model.ShutterFloor.Cause;

/**
 * What the intent asks of the exposure before any meter reading: an aperture, the slowest
 * acceptable shutter speed, and an ISO range.
 *
 * @param depthTarget the aperture the scene's depth calls for, used to rank alternatives
 * @param apertureLimitedByDiffraction the intent wanted a narrower aperture than the cap
 * @param motionFloor the slowest shutter speed the subject allows, even on a tripod; null when
 *     nothing in the frame moves
 * @param subjectLimit why the subject limits the shutter speed; null with no motion floor
 * @param shakeFloor the hand-holding limit at this focal length
 * @param floor the faster of the two
 * @param intendedAperture the aperture the intent asked for, before the lens and diffraction
 *     limited it
 * @param shutterTarget a blur intent's target shutter speed; null otherwise
 * @param blurKind what the blur target is for; null without one
 */
public record ExposurePlan(
    Stop aperture,
    Stop depthTarget,
    boolean apertureLimitedByDiffraction,
    Stop motionFloor,
    SubjectLimit subjectLimit,
    Stop shakeFloor,
    Stop floor,
    Cause floorCause,
    boolean floorBeyondCamera,
    Stop isoCeiling,
    Stop intendedAperture,
    Stop shutterTarget,
    BlurKind blurKind) {

  /** What a blur intent's target shutter speed is for. */
  public enum BlurKind {
    /** A moving person, animal or vehicle, followed with the camera. */
    PANNING,
    /** Water, wind, crowds: anything else that moves. */
    FLOWING,
    /** Moving lights at night. */
    NIGHT_LIGHTS
  }

  /** What makes the subject limit the shutter speed. */
  public enum SubjectLimit {
    MOVEMENT,
    STILL_LIVING_SUBJECT,
    STAR_TRAILS
  }

  public boolean floorFromMotion() {
    return floorCause == Cause.SUBJECT_MOTION;
  }
}
