package com.scenesense.photography.catalogue;

import com.scenesense.photography.equipment.SensorFormat;
import java.util.Map;

/**
 * A lens in the catalogue (PHASE-4-PLAN §3.3). The optics and minimum aperture are always stated,
 * so they are required.
 *
 * @param lensMount a mount id, or {@link #FIXED_MOUNT} for a compact's or bridge camera's lens
 * @param coverage the image circle: the largest sensor format the lens covers
 * @param stabilisation null when the manufacturer doesn't say
 */
public record LensEntry(
    String id,
    Manufacturer manufacturer,
    String model,
    String lensMount,
    SensorFormat coverage,
    Optics optics,
    MinimumAperture minimumAperture,
    CameraEntry.StabilisationGroup stabilisation,
    Map<String, SourceRef> sources,
    Verification verification) {

  public static final String FIXED_MOUNT = "FIXED";

  /** For a prime, the focal lengths are equal and so are the two maximum apertures. */
  public record Optics(
      double focalLengthMinimumMm,
      double focalLengthMaximumMm,
      double maximumApertureWide,
      double maximumApertureTele,
      String source)
      implements Cited {
    public Optics {
      Check.require(
          focalLengthMinimumMm >= 1
              && focalLengthMaximumMm <= 2000
              && focalLengthMaximumMm >= focalLengthMinimumMm,
          "optics focal lengths must be 1–2000 mm, minimum first");
      Check.require(
          maximumApertureWide >= 0.7 && maximumApertureTele >= maximumApertureWide,
          "optics maximum apertures are invalid");
      Check.require(
          focalLengthMaximumMm > focalLengthMinimumMm || maximumApertureTele == maximumApertureWide,
          "a prime has one maximum aperture");
    }

    boolean prime() {
      return focalLengthMaximumMm == focalLengthMinimumMm;
    }
  }

  /**
   * The narrowest aperture at each end of the zoom: on many zooms it changes with focal length, and
   * sources often state it separately from the other optics. Equal for a prime.
   */
  public record MinimumAperture(double wide, double tele, String source) implements Cited {
    public MinimumAperture {
      Check.require(
          wide > 0 && wide <= 64 && tele > 0 && tele <= 64, "minimumAperture must be at most f/64");
    }

    /** The narrowest aperture available at every focal length. */
    public double atEveryFocalLength() {
      return Math.min(wide, tele);
    }
  }

  public LensEntry {
    Check.require(id != null && id.matches("[a-z0-9-]{3,80}"), "lens id is invalid: " + id);
    String where = "lens " + id + ": ";
    Check.require(manufacturer != null, where + "manufacturer is required");
    Check.require(Check.present(model), where + "model is required");
    Check.require(Check.present(lensMount), where + "lensMount is required");
    Check.require(coverage != null, where + "coverage is required");
    Check.require(optics != null, where + "optics is required");
    Check.require(minimumAperture != null, where + "minimumAperture is required");
    Check.require(
        minimumAperture.wide() > optics.maximumApertureWide()
            && minimumAperture.tele() > optics.maximumApertureTele(),
        where + "the minimum aperture must be narrower than the maximum at each end");
    Check.require(
        !optics.prime() || minimumAperture.wide() == minimumAperture.tele(),
        where + "a prime has one minimum aperture");
    Check.require(verification != null, where + "verification is required");
    sources =
        Sources.check(where, sources, CameraEntry.cited(optics, minimumAperture, stabilisation));
  }

  public boolean fixed() {
    return FIXED_MOUNT.equals(lensMount);
  }
}
