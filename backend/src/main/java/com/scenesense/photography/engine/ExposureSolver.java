package com.scenesense.photography.engine;

import com.scenesense.photography.exposure.Stop;
import com.scenesense.photography.intent.IntentProfile;

/**
 * The camera-meter loop (ADR-0005 §3; PHASE-5-PLAN P10). Keeps the metered exposure value and
 * trades aperture, shutter speed and ISO in third stops, so every result is exactly equivalent.
 */
final class ExposureSolver {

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
        shortfall);
  }
}
