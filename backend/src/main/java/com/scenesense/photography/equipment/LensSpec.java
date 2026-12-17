package com.scenesense.photography.equipment;

/**
 * What the engine needs to know about a lens (PROJECT-INSTRUCTIONS §5). For a prime, the focal
 * lengths are equal and so are the two maximum apertures.
 *
 * @param maximumApertureWide the widest f-number at the shortest focal length
 * @param maximumApertureTele the widest f-number at the longest focal length
 * @param minimumAperture the narrowest f-number, e.g. 22
 */
public record LensSpec(
    String name,
    SpecSource source,
    String lensMount,
    double focalLengthMinimumMm,
    double focalLengthMaximumMm,
    double maximumApertureWide,
    double maximumApertureTele,
    double minimumAperture,
    Stabilisation stabilisation) {

  public LensSpec {
    CameraSpec.require(name != null && !name.isBlank(), "name is required");
    CameraSpec.require(source != null, "source is required");
    CameraSpec.require(
        focalLengthMinimumMm > 0 && focalLengthMaximumMm >= focalLengthMinimumMm,
        "focal length range is invalid");
    CameraSpec.require(
        maximumApertureWide > 0 && maximumApertureTele >= maximumApertureWide,
        "maximum apertures are invalid");
    CameraSpec.require(minimumAperture > maximumApertureTele, "minimum aperture is invalid");
    stabilisation = stabilisation == null ? Stabilisation.UNKNOWN : stabilisation;
  }

  public boolean isZoom() {
    return focalLengthMaximumMm > focalLengthMinimumMm;
  }

  /**
   * The widest aperture at {@code focalLengthMm}. Past the wide end of a variable-aperture zoom,
   * the tele-end value: manufacturers state only the two ends, and interpolating between them would
   * invent a specification.
   */
  public double maximumApertureAt(double focalLengthMm) {
    return focalLengthMm <= focalLengthMinimumMm + 0.01 ? maximumApertureWide : maximumApertureTele;
  }

  public boolean covers(double focalLengthMm) {
    return focalLengthMm >= focalLengthMinimumMm - 0.01
        && focalLengthMm <= focalLengthMaximumMm + 0.01;
  }
}
