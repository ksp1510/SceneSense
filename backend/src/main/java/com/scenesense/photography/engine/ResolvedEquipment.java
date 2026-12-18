package com.scenesense.photography.engine;

import com.scenesense.photography.equipment.EquipmentProfile;
import com.scenesense.photography.equipment.SpecSource;
import com.scenesense.photography.equipment.Stabilisation;
import com.scenesense.photography.exposure.Stop;
import com.scenesense.photography.model.EvidenceSource;
import java.util.EnumSet;
import java.util.Set;

/**
 * Equipment limits on the third-stop scale, at the focal length in use. Every recommended value is
 * checked against these.
 *
 * @param maximumAperture widest aperture at this focal length
 * @param minimumAperture narrowest aperture
 * @param diffractionCap narrowest aperture before diffraction visibly softens the image
 * @param stabilisationCreditStops stops of hand-holding gained from stabilisation
 */
public record ResolvedEquipment(
    EquipmentProfile profile,
    double focalLengthMm,
    boolean focalLengthAssumed,
    double cropFactor,
    Stop maximumAperture,
    Stop minimumAperture,
    Stop diffractionCap,
    Stop baseIso,
    Stop maximumIso,
    Stop slowestShutter,
    Stop fastestShutter,
    double stabilisationCreditStops,
    boolean stabilisationKnown,
    boolean variableApertureAssumed) {

  static ResolvedEquipment resolve(
      EquipmentProfile profile, Double requestedFocalLength, PhotographyHeuristics heuristics) {
    var camera = profile.camera();
    var lens = profile.lens();
    double focal =
        requestedFocalLength != null ? requestedFocalLength : lens.focalLengthMaximumMm();
    double crop = camera.effectiveCropFactor();

    Stop maximumAperture = Stop.nearestAperture(lens.maximumApertureAt(focal));
    Stop minimumAperture = Stop.nearestAperture(lens.minimumAperture());
    Stop cap =
        Stop.apertureNoNarrowerThan(heuristics.diffraction().fullFrameSofteningAperture() / crop);

    // Lens and body stabilisation are not added together: synchronised systems don't add up
    // reliably, so the better of the two is credited.
    double credit =
        Math.max(
            credit(lens.stabilisation(), heuristics),
            credit(camera.bodyStabilisation(), heuristics));
    boolean known =
        lens.stabilisation().presence() != Stabilisation.Presence.UNKNOWN
            || camera.bodyStabilisation().presence() == Stabilisation.Presence.YES;

    return new ResolvedEquipment(
        profile,
        focal,
        // A prime has one focal length, so nothing is assumed.
        requestedFocalLength == null && lens.isZoom(),
        crop,
        maximumAperture,
        minimumAperture,
        cap,
        Stop.nearestIso(camera.isoMinimum()),
        Stop.nearestIso(camera.isoMaximum()),
        Stop.nearestShutter(camera.slowestShutterSeconds()),
        Stop.nearestShutter(camera.fastestShutterSeconds()),
        credit,
        known,
        lens.isZoom()
            && lens.maximumApertureTele() > lens.maximumApertureWide()
            && focal > lens.focalLengthMinimumMm() + 0.01
            && focal < lens.focalLengthMaximumMm() - 0.01);
  }

  private static double credit(Stabilisation stabilisation, PhotographyHeuristics heuristics) {
    if (stabilisation.presence() != Stabilisation.Presence.YES) {
      return 0;
    }
    var rules = heuristics.stabilisation();
    return stabilisation.ratedStops() == null
        ? rules.defaultCreditStops()
        : Math.min(stabilisation.ratedStops(), rules.maximumCreditStops());
  }

  public boolean isoAllowed(Stop iso) {
    return iso.compareTo(baseIso) >= 0 && iso.compareTo(maximumIso) <= 0;
  }

  public boolean apertureAllowed(Stop aperture) {
    return aperture.compareTo(maximumAperture) >= 0 && aperture.compareTo(minimumAperture) <= 0;
  }

  public boolean shutterAllowed(Stop shutter) {
    return shutter.compareTo(slowestShutter) >= 0 && shutter.compareTo(fastestShutter) <= 0;
  }

  /**
   * Evidence for a value limited by the camera or lens: the source of each. Only manufacturer data
   * counts as {@link EvidenceSource#EQUIPMENT_SPEC}.
   */
  public Set<EvidenceSource> equipmentEvidence() {
    EnumSet<EvidenceSource> evidence =
        EnumSet.of(evidenceFor(profile.camera().source()), evidenceFor(profile.lens().source()));
    // An ISO or shutter limit the manufacturer doesn't state came from the generic floor
    // (PHASE-4-PLAN D6). Filled capabilities (RAW, bracketing, focus, metering) don't limit the
    // exposure values, so they only appear in the notice.
    if (profile.details().exposureLimitFilled()) {
      evidence.add(EvidenceSource.GENERIC_PROFILE);
    }
    return evidence;
  }

  static EvidenceSource evidenceFor(SpecSource source) {
    return switch (source) {
      case MANUFACTURER_VERIFIED -> EvidenceSource.EQUIPMENT_SPEC;
      case MANUFACTURER_UNVERIFIED -> EvidenceSource.UNVERIFIED_EQUIPMENT_SPEC;
      case USER_INPUT -> EvidenceSource.USER_INPUT;
      case GENERIC, MOCK -> EvidenceSource.GENERIC_PROFILE;
    };
  }
}
