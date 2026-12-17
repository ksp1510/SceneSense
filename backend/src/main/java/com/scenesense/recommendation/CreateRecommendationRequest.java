package com.scenesense.recommendation;

import com.scenesense.photography.equipment.SensorFormat;
import com.scenesense.photography.equipment.Stabilisation;
import com.scenesense.photography.intent.CreativeIntent;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Input for {@code POST /api/v1/recommendations}. The scene facts are never sent: they are loaded
 * from the user's own scene analysis. Limits here only reject nonsense; the engine checks the
 * combination against the equipment.
 *
 * @param intent null for the default intent
 * @param focalLengthMm the focal length the user will shoot at; null to assume the lens's long end
 * @param meterReading null until the user enters what their camera meters
 */
public record CreateRecommendationRequest(
    @NotBlank(message = "A scene analysis is required.") @Size(max = 64) String sceneAnalysisId,
    CreativeIntent intent,
    @DecimalMin(value = "1", message = "Focal length must be at least 1 mm.")
        @DecimalMax(value = "2000", message = "Focal length must be at most 2000 mm.")
        Double focalLengthMm,
    @Valid MeterReadingInput meterReading,
    @NotNull(message = "Equipment is required.") @Valid EquipmentInput equipment) {

  /**
   * What the user's camera meters for the scene, at 0 exposure compensation. Limited to the
   * engine's scales (f/0.8–f/45, 30 s–1/16000 s, ISO 25–409600): a value outside them would be
   * rounded to the end of the scale and change the exposure.
   */
  public record MeterReadingInput(
      @NotNull(message = "Aperture is required.")
          @DecimalMin(value = "0.8", message = "Aperture must be f/0.8 to f/45.")
          @DecimalMax(value = "45", message = "Aperture must be f/0.8 to f/45.")
          Double aperture,
      @NotNull(message = "Shutter speed is required.")
          @DecimalMin(value = "0.0000625", message = "Shutter speed must be 1/16000 s to 30 s.")
          @DecimalMax(value = "30", message = "Shutter speed must be 1/16000 s to 30 s.")
          Double shutterSeconds,
      @NotNull(message = "ISO is required.")
          @DecimalMin(value = "25", message = "ISO must be 25 to 409600.")
          @DecimalMax(value = "409600", message = "ISO must be 25 to 409600.")
          Double iso) {}

  /** Either a generic profile, or the user's own camera and lens. */
  public record EquipmentInput(
      @Size(max = 60) String genericProfileId, @Valid CameraInput camera, @Valid LensInput lens) {

    @AssertTrue(message = "Choose a generic profile, or enter both a camera and a lens.")
    public boolean isOneSource() {
      boolean generic = genericProfileId != null && !genericProfileId.isBlank();
      boolean custom = camera != null && lens != null;
      boolean partial = (camera == null) != (lens == null);
      return generic != custom && !partial;
    }
  }

  /**
   * A camera the user describes. Capabilities not listed are taken from the generic base (every
   * current interchangeable-lens camera has them).
   */
  public record CameraInput(
      @Size(max = 80, message = "Name must be at most 80 characters.") String name,
      @NotNull(message = "Sensor format is required.") SensorFormat sensorFormat,
      @DecimalMin(value = "0.6", message = "Crop factor must be at least 0.6.")
          @DecimalMax(value = "6", message = "Crop factor must be at most 6.")
          Double cropFactor,
      @NotNull(message = "Lowest ISO is required.")
          @DecimalMin(value = "25", message = "Lowest ISO must be at least 25.")
          @DecimalMax(value = "3200", message = "Lowest ISO must be at most 3200.")
          Double isoMinimum,
      @NotNull(message = "Highest ISO is required.")
          @DecimalMin(value = "100", message = "Highest ISO must be at least 100.")
          @DecimalMax(value = "819200", message = "Highest ISO must be at most 819200.")
          Double isoMaximum,
      @NotNull(message = "Slowest shutter speed is required.")
          @DecimalMin(value = "1", message = "Slowest shutter speed must be at least 1 s.")
          @DecimalMax(value = "3600", message = "Slowest shutter speed must be at most 3600 s.")
          Double slowestShutterSeconds,
      @NotNull(message = "Fastest shutter speed is required.")
          @DecimalMin(
              value = "0.000015",
              message = "Fastest shutter speed must be at least 1/64000 s.")
          @DecimalMax(value = "0.034", message = "Fastest shutter speed must be at most 1/30 s.")
          Double fastestShutterSeconds,
      @Valid StabilisationInput stabilisation,
      Boolean faceEyeDetection,
      Boolean animalDetection,
      Boolean tracking,
      Boolean spotMetering,
      Boolean bracketing) {

    /** Capability flags are optional; a missing flag means the camera doesn't have it. */
    static boolean has(Boolean flag) {
      return Boolean.TRUE.equals(flag);
    }

    @AssertTrue(message = "Highest ISO must be at least the lowest ISO.")
    public boolean isIsoRangeValid() {
      return isoMinimum == null || isoMaximum == null || isoMaximum >= isoMinimum;
    }
  }

  /** A lens the user describes. For a prime, the two focal lengths and apertures are equal. */
  public record LensInput(
      @Size(max = 80, message = "Name must be at most 80 characters.") String name,
      @NotNull(message = "Shortest focal length is required.")
          @DecimalMin(value = "1", message = "Focal length must be at least 1 mm.")
          @DecimalMax(value = "2000", message = "Focal length must be at most 2000 mm.")
          Double focalLengthMinimumMm,
      @NotNull(message = "Longest focal length is required.")
          @DecimalMin(value = "1", message = "Focal length must be at least 1 mm.")
          @DecimalMax(value = "2000", message = "Focal length must be at most 2000 mm.")
          Double focalLengthMaximumMm,
      @NotNull(message = "Widest aperture is required.")
          @DecimalMin(value = "0.7", message = "Aperture must be at least f/0.7.")
          @DecimalMax(value = "32", message = "Widest aperture must be at most f/32.")
          Double maximumApertureWide,
      @NotNull(message = "Widest aperture at the long end is required.")
          @DecimalMin(value = "0.7", message = "Aperture must be at least f/0.7.")
          @DecimalMax(value = "32", message = "Widest aperture must be at most f/32.")
          Double maximumApertureTele,
      @NotNull(message = "Narrowest aperture is required.")
          @DecimalMin(value = "2", message = "Narrowest aperture must be at least f/2.")
          @DecimalMax(value = "64", message = "Narrowest aperture must be at most f/64.")
          Double minimumAperture,
      @Valid StabilisationInput stabilisation) {

    @AssertTrue(message = "The longest focal length must be at least the shortest.")
    public boolean isFocalRangeValid() {
      return focalLengthMinimumMm == null
          || focalLengthMaximumMm == null
          || focalLengthMaximumMm >= focalLengthMinimumMm;
    }

    @AssertTrue(
        message = "The widest aperture at the long end can't be wider than at the short end.")
    public boolean isMaximumAperturesValid() {
      return maximumApertureWide == null
          || maximumApertureTele == null
          || maximumApertureTele >= maximumApertureWide;
    }

    @AssertTrue(message = "The narrowest aperture must be narrower than the widest.")
    public boolean isMinimumApertureValid() {
      return minimumAperture == null
          || maximumApertureTele == null
          || minimumAperture > maximumApertureTele;
    }
  }

  /** Stabilisation as the user knows it: yes, no or unknown, with the rated stops if known. */
  public record StabilisationInput(
      @NotNull(message = "Say whether it is stabilised.") Stabilisation.Presence presence,
      @DecimalMin(value = "0.5", message = "Rated stops must be at least 0.5.")
          @DecimalMax(value = "10", message = "Rated stops must be at most 10.")
          Double ratedStops) {

    @AssertTrue(message = "Rated stops apply only to stabilised equipment.")
    public boolean isRatedStopsValid() {
      return ratedStops == null || presence == Stabilisation.Presence.YES;
    }

    Stabilisation toStabilisation() {
      return new Stabilisation(presence, ratedStops);
    }
  }
}
