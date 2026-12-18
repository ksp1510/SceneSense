package com.scenesense.photography.engine;

import com.scenesense.photography.engine.ExposurePlan.BlurKind;
import com.scenesense.photography.exposure.Stop;
import com.scenesense.photography.intent.IntentProfile;
import com.scenesense.photography.intent.IntentProfile.WhenTooBright;

/**
 * The camera-meter loop (ADR-0005 §3; PHASE-5-PLAN P10). Keeps the metered exposure value and
 * trades aperture, shutter speed and ISO in third stops, so every result is exactly equivalent.
 */
final class ExposureSolver {

  private static final int THIRDS_PER_STOP = 3;

  private ExposureSolver() {}

  static ExposureSolution solve(
      MeterReading reading, IntentProfile intent, ExposurePlan plan, ResolvedEquipment gear) {
    int ev = reading.ev100Thirds();
    int aperture = plan.aperture().index();
    int iso = gear.baseIso().index();
    // ev = aperture + shutter − iso
    int shutter = ev + iso - aperture;
    int floor = plan.floor().index();
    boolean apertureOpened = false;
    boolean isoAboveCeiling = false;
    boolean tripod = false;
    boolean floorUnreachable = false;

    // 1. Raise ISO up to the intent's ceiling.
    while (shutter < floor && iso < plan.isoCeiling().index()) {
      iso++;
      shutter++;
    }
    // 2. Open the aperture, if the intent allows it or subject motion requires it.
    if (shutter < floor && (intent.allowApertureOpening() || plan.floorFromMotion())) {
      while (shutter < floor && aperture > gear.maximumAperture().index()) {
        aperture--;
        shutter++;
        apertureOpened = true;
      }
    }
    // 3. Still too slow.
    if (shutter < floor) {
      if (plan.floorFromMotion()) {
        // A tripod doesn't stop subject motion; trade noise for sharpness, up to the camera's
        // limit.
        while (shutter < floor && iso < gear.maximumIso().index()) {
          iso++;
          shutter++;
          isoAboveCeiling = true;
        }
        floorUnreachable = shutter < floor;
        // The subject still blurs, but on a tripod at least the camera won't add shake.
        tripod = floorUnreachable && shutter < plan.shakeFloor().index();
      } else {
        // Camera shake sets the floor and a tripod is needed anyway. On a tripod a slow shutter
        // speed costs nothing, so go back to the intended aperture and base ISO...
        aperture = plan.aperture().index();
        iso = gear.baseIso().index();
        shutter = ev + iso - aperture;
        apertureOpened = false;
        isoAboveCeiling = false;
        // ...unless the subject itself limits the shutter speed even on a tripod (a still
        // person, stars): then raise ISO and open up for that limit instead.
        if (plan.motionFloor() != null && shutter < plan.motionFloor().index()) {
          int subjectFloor = plan.motionFloor().index();
          while (shutter < subjectFloor && iso < plan.isoCeiling().index()) {
            iso++;
            shutter++;
          }
          while (shutter < subjectFloor && aperture > gear.maximumAperture().index()) {
            aperture--;
            shutter++;
            apertureOpened = true;
          }
          while (shutter < subjectFloor && iso < gear.maximumIso().index()) {
            iso++;
            shutter++;
            isoAboveCeiling = true;
          }
          floorUnreachable = shutter < subjectFloor;
        }
        tripod = shutter < plan.shakeFloor().index();
      }
    }

    // 4. Too bright for the fastest shutter: stop down within the intent's limits, ISO is at base.
    int fastest = gear.fastestShutter().index();
    int narrowest = Math.min(gear.minimumAperture().index(), gear.diffractionCap().index());
    while (shutter > fastest && iso > gear.baseIso().index()) {
      iso--;
      shutter--;
    }
    int ndStops = 0;
    if (intent.whenTooBright() == WhenTooBright.KEEP_APERTURE && shutter > fastest) {
      // Keep the intent's aperture: an ND filter takes away the excess.
      ndStops = ndStops(shutter - fastest);
      shutter = fastest - (ndStops * THIRDS_PER_STOP - (shutter - fastest));
    }
    while (shutter > fastest && aperture < narrowest) {
      aperture++;
      shutter--;
    }
    int shortfall = 0;
    if (shutter > fastest) {
      shortfall = shutter - fastest;
      shutter = fastest;
    }
    // 5. Too dark for the slowest shutter speed (beyond this, Bulb mode).
    int slowest = gear.slowestShutter().index();
    if (shutter < slowest) {
      shortfall = shutter - slowest;
      shutter = slowest;
    }

    return new ExposureSolution(
        Stop.aperture(aperture),
        Stop.shutter(shutter),
        Stop.iso(iso),
        tripod,
        isoAboveCeiling,
        apertureOpened,
        floorUnreachable,
        shortfall,
        ndStops);
  }

  /**
   * A blur intent (CREATIVE-INTENTS §2 E5): the shutter speed is a target, no faster than the
   * effect needs. Too bright: narrow the aperture up to the diffraction cap, then an ND filter.
   * Darker: a slower speed only adds blur, except when panning, which needs about the target.
   */
  static ExposureSolution solveForBlur(
      MeterReading reading, ExposurePlan plan, ResolvedEquipment gear) {
    int ev = reading.ev100Thirds();
    int aperture = plan.aperture().index();
    int iso = gear.baseIso().index();
    int shutter = ev + iso - aperture;
    int target = plan.shutterTarget().index();
    int narrowest =
        Math.max(aperture, Math.min(gear.minimumAperture().index(), gear.diffractionCap().index()));
    boolean apertureOpened = false;
    int ndStops = 0;

    if (shutter > target) {
      while (shutter > target && aperture < narrowest) {
        aperture++;
        shutter--;
      }
      if (shutter > target) {
        ndStops = ndStops(shutter - target);
        shutter = target - (ndStops * THIRDS_PER_STOP - (shutter - target));
      }
    } else if (plan.blurKind() == BlurKind.PANNING) {
      // Panning much slower than the target smears the subject too: raise ISO within the
      // intent's ceiling, then open up.
      while (shutter < target && iso < plan.isoCeiling().index()) {
        iso++;
        shutter++;
      }
      while (shutter < target && aperture > gear.maximumAperture().index()) {
        aperture--;
        shutter++;
        apertureOpened = true;
      }
    }

    int shortfall = 0;
    int slowest = gear.slowestShutter().index();
    if (shutter < slowest) {
      // With a filter, the camera can't go slow enough to absorb the filter's rounding: a little
      // too bright. Without one, too dark for timed exposures.
      shortfall = ndStops > 0 ? slowest - shutter : shutter - slowest;
      shutter = slowest;
    }
    // Panning is hand-held by design; everything else slower than the shake floor needs support.
    boolean tripod = plan.blurKind() != BlurKind.PANNING && shutter < plan.shakeFloor().index();
    return new ExposureSolution(
        Stop.aperture(aperture),
        Stop.shutter(shutter),
        Stop.iso(iso),
        tripod,
        false,
        apertureOpened,
        false,
        shortfall,
        ndStops);
  }

  /** Filters come in whole stops: the weakest that covers the excess. */
  private static int ndStops(int excessThirds) {
    return (excessThirds + THIRDS_PER_STOP - 1) / THIRDS_PER_STOP;
  }
}
