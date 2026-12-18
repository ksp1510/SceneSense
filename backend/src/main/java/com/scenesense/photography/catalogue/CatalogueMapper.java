package com.scenesense.photography.catalogue;

import com.scenesense.photography.equipment.CameraSpec;
import com.scenesense.photography.equipment.EquipmentDetails;
import com.scenesense.photography.equipment.EquipmentDetails.CameraField;
import com.scenesense.photography.equipment.EquipmentProfile;
import com.scenesense.photography.equipment.ExposureMode;
import com.scenesense.photography.equipment.FocusArea;
import com.scenesense.photography.equipment.FocusMode;
import com.scenesense.photography.equipment.GenericEquipment;
import com.scenesense.photography.equipment.GenericProfile;
import com.scenesense.photography.equipment.LensSpec;
import com.scenesense.photography.equipment.MeteringMode;
import com.scenesense.photography.equipment.SensorFormat;
import com.scenesense.photography.equipment.SpecSource;
import com.scenesense.photography.equipment.Stabilisation;
import java.util.EnumSet;
import java.util.Set;

/**
 * Turns a catalogue pairing into the engine's camera and lens (PHASE-4-PLAN §4.3). A value the
 * manufacturer doesn't state comes from the generic floor and is recorded, so its evidence and a
 * notice say so (D6). Only a fully verified pairing maps to {@link
 * SpecSource#MANUFACTURER_VERIFIED}.
 */
public final class CatalogueMapper {

  private final GenericEquipment generic;

  public CatalogueMapper(GenericEquipment generic) {
    this.generic = generic;
  }

  public EquipmentProfile profile(Catalogue.Pairing pairing) {
    LensEntry l = pairing.lens();
    SpecSource source =
        pairing.verified() ? SpecSource.MANUFACTURER_VERIFIED : SpecSource.MANUFACTURER_UNVERIFIED;
    String mountName = pairing.mount() == null ? LensEntry.FIXED_MOUNT : pairing.mount().id();
    Body body = body(pairing.camera(), pairing.format(), pairing.cropFactor(), mountName, source);
    var optics = l.optics();
    LensSpec lens =
        new LensSpec(
            l.manufacturer().displayName() + " " + l.model(),
            source,
            mountName,
            optics.focalLengthMinimumMm(),
            optics.focalLengthMaximumMm(),
            optics.maximumApertureWide(),
            optics.maximumApertureTele(),
            // On a zoom whose narrowest aperture changes with focal length, the one available at
            // every focal length: the engine's lens has one minimum aperture.
            l.minimumAperture().atEveryFocalLength(),
            l.stabilisation() == null
                ? Stabilisation.UNKNOWN
                : l.stabilisation().toStabilisation());
    return new EquipmentProfile(body.camera(), lens, body.details(pairing.cropMode()));
  }

  /**
   * A catalogue body with a lens the user describes (PHASE-4-PLAN §14.5). The lens's coverage isn't
   * known, so the body's own format is used, without crop mode. The body's values are verified only
   * when the body and its mount are.
   *
   * @param userLens the user's lens, with the body's mount as its {@code lensMount}
   */
  public EquipmentProfile profile(CameraEntry camera, MountEntry mount, LensSpec userLens) {
    Check.require(
        !camera.mount().fixedLens() && mount.id().equals(camera.mount().lensMount()),
        "the mount must be the body's own lens mount");
    Check.require(
        mount.id().equals(userLens.lensMount()), "the user's lens must carry the body's mount");
    SpecSource source =
        camera.verification().verified() && mount.verification().verified()
            ? SpecSource.MANUFACTURER_VERIFIED
            : SpecSource.MANUFACTURER_UNVERIFIED;
    Body body =
        body(camera, camera.sensor().format(), camera.sensor().cropFactor(), mount.id(), source);
    return new EquipmentProfile(body.camera(), userLens, body.details(false));
  }

  /** The engine's camera for a catalogue body, with what was filled and its shutter details. */
  private record Body(
      CameraSpec camera, Set<CameraField> filled, Double electronic, boolean electronicOnly) {

    EquipmentDetails details(boolean cropMode) {
      return new EquipmentDetails(filled, cropMode, electronic, electronicOnly);
    }
  }

  private Body body(
      CameraEntry c, SensorFormat format, Double cropFactor, String mountName, SpecSource source) {
    CameraSpec floor = floorCamera(format);
    GenericEquipment.Capabilities base = generic.baseCapabilities();
    Set<CameraField> filled = EnumSet.noneOf(CameraField.class);

    var iso = c.iso();
    double isoMin =
        value(
            iso == null ? null : iso.nativeMinimum(),
            floor.isoMinimum(),
            CameraField.ISO_MINIMUM,
            filled);
    double isoMax =
        value(
            iso == null ? null : iso.nativeMaximum(),
            floor.isoMaximum(),
            CameraField.ISO_MAXIMUM,
            filled);
    var shutter = c.shutter();
    double slowest =
        value(
            shutter == null ? null : planningSlowest(shutter),
            floor.slowestShutterSeconds(),
            CameraField.SLOWEST_SHUTTER,
            filled);
    double fastest =
        value(
            shutter == null ? null : planningFastest(shutter),
            floor.fastestShutterSeconds(),
            CameraField.FASTEST_SHUTTER,
            filled);
    // A stated value beyond the floor's other end would make an impossible range: keep the stated
    // one and fall back to it for the other end rather than inventing.
    if (isoMax < isoMin) {
      if (filled.contains(CameraField.ISO_MAXIMUM)) {
        isoMax = isoMin;
      } else {
        isoMin = isoMax;
      }
    }
    if (slowest < fastest) {
      if (filled.contains(CameraField.SLOWEST_SHUTTER)) {
        slowest = fastest;
      } else {
        fastest = slowest;
      }
    }

    Set<ExposureMode> exposureModes = c.exposureModes().values();
    var af = c.autofocus();
    Set<FocusMode> focusModes =
        value(
            af == null ? null : af.focusModes(),
            base.focusModes(),
            CameraField.FOCUS_MODES,
            filled);
    Set<FocusArea> focusAreas =
        value(
            af == null ? null : af.focusAreas(),
            base.focusAreas(),
            CameraField.FOCUS_AREAS,
            filled);
    Set<MeteringMode> metering =
        value(
            c.metering() == null ? null : c.metering().values(),
            base.meteringModes(),
            CameraField.METERING_MODES,
            filled);

    var formats = c.imageFormats();
    boolean raw;
    if (formats == null || formats.values() == null) {
      // Not stated: assume no RAW, so RAW is never recommended for a camera that may lack it.
      raw = false;
      filled.add(CameraField.RAW);
    } else {
      raw = formats.values().contains(ImageFormat.RAW);
    }
    boolean bracketing =
        value(
            formats == null ? null : formats.bracketing(),
            base.supportsBracketing(),
            CameraField.BRACKETING,
            filled);

    CameraSpec camera =
        new CameraSpec(
            c.manufacturer().displayName() + " " + c.model(),
            source,
            format,
            cropFactor,
            mountName,
            isoMin,
            isoMax,
            slowest,
            fastest,
            exposureModes,
            focusModes,
            focusAreas,
            metering,
            c.stabilisation() == null ? Stabilisation.UNKNOWN : c.stabilisation().toStabilisation(),
            raw,
            bracketing);
    Double electronic = shutter == null ? null : shutter.electronicFastestSeconds();
    return new Body(
        camera,
        filled,
        electronic != null && electronic < fastest ? electronic : null,
        shutter != null && electronicOnly(shutter));
  }

  /** The mechanical range (D8), or the electronic one on a body with no mechanical shutter. */
  private static Double planningSlowest(CameraEntry.Shutter s) {
    return electronicOnly(s) ? s.electronicSlowestSeconds() : s.mechanicalSlowestSeconds();
  }

  private static Double planningFastest(CameraEntry.Shutter s) {
    return electronicOnly(s) ? s.electronicFastestSeconds() : s.mechanicalFastestSeconds();
  }

  private static boolean electronicOnly(CameraEntry.Shutter s) {
    return s.mechanicalSlowestSeconds() == null
        && s.mechanicalFastestSeconds() == null
        && (s.electronicSlowestSeconds() != null || s.electronicFastestSeconds() != null);
  }

  /** The generic camera for this format (its values are the conservative floor), or any if none. */
  private CameraSpec floorCamera(SensorFormat format) {
    return generic.profiles().stream()
        .map(GenericProfile::camera)
        .filter(cam -> cam.sensorFormat() == format)
        .findFirst()
        .orElse(generic.profiles().getFirst().camera());
  }

  private static <T> T value(T stated, T floor, CameraField field, Set<CameraField> filled) {
    if (stated != null) {
      return stated;
    }
    filled.add(field);
    return floor;
  }
}
