package com.scenesense.photography.catalogue;

import com.scenesense.photography.equipment.ExposureMode;
import com.scenesense.photography.equipment.FocusArea;
import com.scenesense.photography.equipment.FocusMode;
import com.scenesense.photography.equipment.MeteringMode;
import com.scenesense.photography.equipment.SensorFormat;
import com.scenesense.photography.equipment.Stabilisation;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/**
 * A camera body in the catalogue (PHASE-4-PLAN §3.2). Each group of values cites one of the entry's
 * sources. A value the manufacturer doesn't state is null, never guessed (D6); the sensor, mount
 * and exposure modes are always stated, so they are required.
 *
 * @param iso null when the manufacturer states no ISO range
 */
public record CameraEntry(
    String id,
    Manufacturer manufacturer,
    String model,
    CameraType type,
    Sensor sensor,
    Mount mount,
    Iso iso,
    Shutter shutter,
    ExposureModes exposureModes,
    Autofocus autofocus,
    Metering metering,
    StabilisationGroup stabilisation,
    ImageFormats imageFormats,
    Map<String, SourceRef> sources,
    Verification verification) {

  /**
   * @param cropFactor the manufacturer's stated crop factor; null for the format's nominal one
   */
  public record Sensor(SensorFormat format, Double cropFactor, String source) implements Cited {
    public Sensor {
      Check.require(format != null, "sensor.format is required");
      Check.require(
          cropFactor == null || (cropFactor >= 0.6 && cropFactor <= 6),
          "sensor.cropFactor must be 0.6–6");
    }
  }

  /**
   * Interchangeable-lens bodies name their mount; compacts and bridge cameras name their built-in
   * lens instead.
   *
   * @param autoCrop lens coverages for which the manufacturer documents that the body crops the
   *     frame automatically (§4.2), with the crop factor it then uses
   */
  public record Mount(
      String lensMount, String builtInLensId, List<AutoCrop> autoCrop, String source)
      implements Cited {
    public Mount {
      Check.require(
          Check.present(lensMount) != Check.present(builtInLensId),
          "mount needs either lensMount or builtInLensId");
      Check.require(!LensEntry.FIXED_MOUNT.equals(lensMount), "a body's lensMount can't be FIXED");
      autoCrop = autoCrop == null ? List.of() : List.copyOf(autoCrop);
      Check.require(
          builtInLensId == null || autoCrop.isEmpty(), "a built-in lens has no crop mode");
      Check.require(
          autoCrop.stream().map(AutoCrop::coverage).distinct().count() == autoCrop.size(),
          "autoCrop lists a coverage twice");
    }

    public boolean fixedLens() {
      return builtInLensId != null;
    }
  }

  public record AutoCrop(SensorFormat coverage, double cropFactor) {
    public AutoCrop {
      Check.require(coverage != null, "autoCrop.coverage is required");
      Check.require(cropFactor >= 0.6 && cropFactor <= 6, "autoCrop.cropFactor must be 0.6–6");
    }
  }

  /** Native range; the extended range is recorded but never recommended (D9). */
  public record Iso(
      Double nativeMinimum,
      Double nativeMaximum,
      Double extendedMinimum,
      Double extendedMaximum,
      String source)
      implements Cited {
    public Iso {
      for (Double v : new Double[] {nativeMinimum, nativeMaximum}) {
        Check.require(v == null || (v >= 25 && v <= 819200), "native ISO values must be 25–819200");
      }
      // Some bodies extend far beyond their native range (the Nikon D7500 to ISO 1,640,000). The
      // extended range is recorded but never recommended (D9).
      for (Double v : new Double[] {extendedMinimum, extendedMaximum}) {
        Check.require(
            v == null || (v >= 25 && v <= 3_280_000), "extended ISO values must be 25–3280000");
      }
      Check.require(
          nativeMinimum == null || nativeMaximum == null || nativeMaximum >= nativeMinimum,
          "iso.nativeMaximum is below nativeMinimum");
    }
  }

  /**
   * Mechanical and electronic ranges are recorded separately (D8). A body with no mechanical
   * shutter leaves the mechanical fields null, and the engine plans with its electronic range.
   */
  public record Shutter(
      Double mechanicalSlowestSeconds,
      Double mechanicalFastestSeconds,
      Double electronicSlowestSeconds,
      Double electronicFastestSeconds,
      Boolean bulb,
      String source)
      implements Cited {
    public Shutter {
      Check.require(
          mechanicalSlowestSeconds == null
              || (mechanicalSlowestSeconds >= 1 && mechanicalSlowestSeconds <= 3600),
          "shutter.mechanicalSlowestSeconds must be 1–3600 s");
      Check.require(
          mechanicalFastestSeconds == null
              || (mechanicalFastestSeconds >= 1 / 64000.0 && mechanicalFastestSeconds <= 1 / 30.0),
          "shutter.mechanicalFastestSeconds must be 1/64000–1/30 s");
      Check.require(
          electronicSlowestSeconds == null
              || (electronicSlowestSeconds >= 1 && electronicSlowestSeconds <= 3600),
          "shutter.electronicSlowestSeconds must be 1–3600 s");
      Check.require(
          electronicFastestSeconds == null
              || (electronicFastestSeconds >= 1 / 256000.0 && electronicFastestSeconds <= 1 / 30.0),
          "shutter.electronicFastestSeconds must be 1/256000–1/30 s");
    }
  }

  public record ExposureModes(Set<ExposureMode> values, String source) implements Cited {
    public ExposureModes {
      Check.require(values != null && !values.isEmpty(), "exposureModes.values is required");
      values = Set.copyOf(values);
    }
  }

  /** Either list may be null when not stated. */
  public record Autofocus(Set<FocusMode> focusModes, Set<FocusArea> focusAreas, String source)
      implements Cited {
    public Autofocus {
      focusModes = emptyToNull(focusModes);
      focusAreas = emptyToNull(focusAreas);
    }
  }

  public record Metering(Set<MeteringMode> values, String source) implements Cited {
    public Metering {
      values = emptyToNull(values);
    }
  }

  /** In-body stabilisation, with the manufacturer's (CIPA) rating when stated. */
  public record StabilisationGroup(
      Stabilisation.Presence presence, Double ratedStops, String source) implements Cited {
    public StabilisationGroup {
      Check.require(presence != null, "stabilisation.presence is required");
      // Validates the combination.
      new Stabilisation(presence, ratedStops);
    }

    public Stabilisation toStabilisation() {
      return new Stabilisation(presence, ratedStops);
    }
  }

  /**
   * @param values null when not stated; @param bracketing null when not stated
   */
  public record ImageFormats(Set<ImageFormat> values, Boolean bracketing, String source)
      implements Cited {
    public ImageFormats {
      values = emptyToNull(values);
    }
  }

  public CameraEntry {
    Check.require(id != null && id.matches("[a-z0-9-]{3,80}"), "camera id is invalid: " + id);
    String where = "camera " + id + ": ";
    Check.require(manufacturer != null, where + "manufacturer is required");
    Check.require(Check.present(model), where + "model is required");
    Check.require(type != null, where + "type is required");
    Check.require(sensor != null, where + "sensor is required");
    Check.require(mount != null, where + "mount is required");
    Check.require(exposureModes != null, where + "exposureModes is required");
    Check.require(
        mount.fixedLens() == (type == CameraType.COMPACT || type == CameraType.BRIDGE),
        where + "compacts and bridge cameras have a built-in lens; other types a mount");
    Check.require(verification != null, where + "verification is required");
    sources =
        Sources.check(
            where,
            sources,
            cited(
                sensor,
                mount,
                iso,
                shutter,
                exposureModes,
                autofocus,
                metering,
                stabilisation,
                imageFormats));
  }

  static List<Cited> cited(Cited... groups) {
    List<Cited> present = new ArrayList<>();
    Stream.of(groups).filter(g -> g != null).forEach(present::add);
    return present;
  }

  private static <T> Set<T> emptyToNull(Set<T> values) {
    return values == null || values.isEmpty() ? null : Set.copyOf(values);
  }
}
