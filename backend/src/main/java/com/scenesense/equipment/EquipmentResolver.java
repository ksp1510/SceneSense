package com.scenesense.equipment;

import com.scenesense.catalogue.CatalogueProperties;
import com.scenesense.common.error.ApiException;
import com.scenesense.equipment.UserEquipment.CameraPart;
import com.scenesense.equipment.UserEquipment.LensPart;
import com.scenesense.photography.catalogue.CameraEntry;
import com.scenesense.photography.catalogue.Catalogue;
import com.scenesense.photography.catalogue.CatalogueMapper;
import com.scenesense.photography.catalogue.LensEntry;
import com.scenesense.photography.catalogue.MountEntry;
import com.scenesense.photography.equipment.CameraSpec;
import com.scenesense.photography.equipment.EquipmentProfile;
import com.scenesense.photography.equipment.FocusArea;
import com.scenesense.photography.equipment.GenericEquipment;
import com.scenesense.photography.equipment.GenericProfile;
import com.scenesense.photography.equipment.LensSpec;
import com.scenesense.photography.equipment.MeteringMode;
import com.scenesense.photography.equipment.SpecSource;
import com.scenesense.photography.equipment.Stabilisation;
import com.scenesense.recommendation.CreateRecommendationRequest.CameraInput;
import com.scenesense.recommendation.CreateRecommendationRequest.LensInput;
import com.scenesense.recommendation.CreateRecommendationRequest.StabilisationInput;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Turns every kind of equipment a request can name into the engine's camera and lens: a generic
 * profile, values the user enters, a catalogue body and lens, or a saved kit's parts. Catalogue
 * entries count only where the server shows them (PHASE-4-PLAN D4, §14.1 S4).
 */
@Component
public class EquipmentResolver {

  public static final String USER_CAMERA_NAME = "Your camera";
  public static final String USER_LENS_NAME = "Your lens";
  private static final String UNSPECIFIED_MOUNT = "Not specified";

  private final GenericEquipment generic;
  private final Catalogue catalogue;
  private final CatalogueMapper mapper;
  private final boolean showUnverified;

  public EquipmentResolver(
      GenericEquipment generic,
      Catalogue catalogue,
      CatalogueMapper mapper,
      CatalogueProperties catalogueProperties) {
    this.generic = generic;
    this.catalogue = catalogue;
    this.mapper = mapper;
    this.showUnverified = catalogueProperties.showUnverified();
  }

  public int catalogueVersion() {
    return catalogue.version();
  }

  public EquipmentProfile generic(String id, String field) {
    return generic
        .profile(id)
        .map(GenericProfile::equipment)
        .orElseThrow(() -> ApiException.validation(field, "Unknown generic equipment profile."));
  }

  /** A catalogue body and lens; {@code field} prefixes the error fields. */
  public EquipmentProfile catalogue(String cameraId, String lensId, String field) {
    CameraEntry camera = camera(cameraId, field + ".cameraId");
    LensEntry lens =
        catalogue
            .lens(lensId, showUnverified)
            .orElseThrow(() ->
                ApiException.validation(
                    field + ".lensId", "This lens isn't available in the catalogue."));
    return catalogue
        .pairing(camera, lens, showUnverified)
        .map(mapper::profile)
        .orElseThrow(
            () -> ApiException.validation(field + ".lensId", "This lens doesn't fit this camera."));
  }

  /**
   * A saved kit's camera with one of its lenses. A catalogue body takes a catalogue lens that fits
   * it, or a lens the user describes; a body the user describes takes only a described lens, as
   * there is no mount to check a catalogue lens against.
   */
  public EquipmentProfile kit(
      CameraPart camera, LensPart lens, String cameraField, String lensField) {
    if (camera.fromCatalogue()) {
      if (lens.fromCatalogue()) {
        CameraEntry body = camera(camera.catalogueId(), cameraField);
        LensEntry entry =
            catalogue
                .lens(lens.catalogueId(), showUnverified)
                .orElseThrow(() ->
                    ApiException.validation(
                        lensField, "This lens isn't available in the catalogue."));
        return catalogue
            .pairing(body, entry, showUnverified)
            .map(mapper::profile)
            .orElseThrow(
                () -> ApiException.validation(lensField, "This lens doesn't fit this camera."));
      }
      CameraEntry body = camera(camera.catalogueId(), cameraField);
      if (body.mount().fixedLens()) {
        throw ApiException.validation(
            lensField, "This camera has a built-in lens, so it takes no other lens.");
      }
      MountEntry mount = mount(body, cameraField);
      return consistent(
          () -> mapper.profile(body, mount, userLens(lens.userEntered(), mount.id())), lensField);
    }
    if (lens.fromCatalogue()) {
      throw ApiException.validation(
          lensField,
          "A catalogue lens needs a camera from the catalogue, so the two can be checked.");
    }
    return userEntered(camera.userEntered(), lens.userEntered(), cameraField);
  }

  /**
   * The user's own camera and lens. Capabilities start from the generic base, plus what the user
   * says their camera has.
   */
  public EquipmentProfile userEntered(CameraInput c, LensInput l, String field) {
    return consistent(
        () -> new EquipmentProfile(userCamera(c), userLens(l, UNSPECIFIED_MOUNT)), field);
  }

  /** How a saved part reads, for the kit's response. */
  public PartView describe(CameraPart part) {
    if (!part.fromCatalogue()) {
      return new PartView(
          nameOr(part.userEntered().name(), USER_CAMERA_NAME), SpecSource.USER_INPUT, true);
    }
    Optional<CameraEntry> entry = catalogue.camera(part.catalogueId(), showUnverified);
    Optional<MountEntry> mount = entry.flatMap(c -> visibleMount(c));
    boolean available = entry.isPresent() && (entry.get().mount().fixedLens() || mount.isPresent());
    return entry
        .map(c ->
            new PartView(
                c.manufacturer().displayName() + " " + c.model(),
                c.verification().verified()
                        && mount.map(m -> m.verification().verified()).orElse(true)
                    ? SpecSource.MANUFACTURER_VERIFIED
                    : SpecSource.MANUFACTURER_UNVERIFIED,
                available))
        .orElseGet(() -> new PartView(null, null, false));
  }

  /** How a saved lens reads on its kit's camera; {@code cropMode} only for a catalogue pairing. */
  public LensView describe(CameraPart camera, LensPart lens) {
    if (!lens.fromCatalogue()) {
      boolean fits =
          !camera.fromCatalogue()
              || catalogue
                  .camera(camera.catalogueId(), showUnverified)
                  .map(c -> !c.mount().fixedLens())
                  .orElse(false);
      return new LensView(
          nameOr(lens.userEntered().name(), USER_LENS_NAME),
          SpecSource.USER_INPUT,
          fits,
          false,
          lens.userEntered().focalLengthMinimumMm(),
          lens.userEntered().focalLengthMaximumMm());
    }
    Optional<LensEntry> entry = catalogue.lens(lens.catalogueId(), showUnverified);
    if (entry.isEmpty()) {
      return new LensView(null, null, false, false, null, null);
    }
    LensEntry l = entry.get();
    String name = l.manufacturer().displayName() + " " + l.model();
    Optional<Catalogue.Pairing> pairing =
        camera.fromCatalogue()
            ? catalogue
                .camera(camera.catalogueId(), showUnverified)
                .flatMap(c -> catalogue.pairing(c, l, showUnverified))
            : Optional.empty();
    SpecSource source =
        l.verification().verified()
            ? SpecSource.MANUFACTURER_VERIFIED
            : SpecSource.MANUFACTURER_UNVERIFIED;
    return new LensView(
        name,
        source,
        pairing.isPresent(),
        pairing.map(Catalogue.Pairing::cropMode).orElse(false),
        l.optics().focalLengthMinimumMm(),
        l.optics().focalLengthMaximumMm());
  }

  /**
   * @param name null when the catalogue entry isn't available
   * @param source null when the catalogue entry isn't available
   * @param available the part can be used for recommendations
   */
  public record PartView(String name, SpecSource source, boolean available) {}

  /** As {@link PartView}, with the lens's focal range (null when the entry isn't available). */
  public record LensView(
      String name,
      SpecSource source,
      boolean available,
      boolean cropMode,
      Double focalLengthMinimumMm,
      Double focalLengthMaximumMm) {}

  private CameraEntry camera(String id, String field) {
    return catalogue
        .camera(id, showUnverified)
        .orElseThrow(
            () -> ApiException.validation(field, "This camera isn't available in the catalogue."));
  }

  private MountEntry mount(CameraEntry body, String field) {
    return visibleMount(body)
        .orElseThrow(
            () -> ApiException.validation(field, "This camera's lens mount isn't available yet."));
  }

  private Optional<MountEntry> visibleMount(CameraEntry body) {
    return body.mount().fixedLens()
        ? Optional.empty()
        : catalogue
            .mount(body.mount().lensMount())
            .filter(m -> m.verification().visible(showUnverified));
  }

  private CameraSpec userCamera(CameraInput c) {
    GenericEquipment.Capabilities base = generic.baseCapabilities();
    Set<FocusArea> areas = EnumSet.copyOf(base.focusAreas());
    if (CameraInput.has(c.faceEyeDetection())) {
      areas.add(FocusArea.FACE_EYE_DETECTION);
    }
    if (CameraInput.has(c.animalDetection())) {
      areas.add(FocusArea.ANIMAL_DETECTION);
    }
    if (CameraInput.has(c.tracking())) {
      areas.add(FocusArea.TRACKING);
    }
    Set<MeteringMode> metering = EnumSet.copyOf(base.meteringModes());
    if (CameraInput.has(c.spotMetering())) {
      metering.add(MeteringMode.SPOT);
    }
    return new CameraSpec(
        nameOr(c.name(), USER_CAMERA_NAME),
        SpecSource.USER_INPUT,
        c.sensorFormat(),
        c.cropFactor(),
        UNSPECIFIED_MOUNT,
        c.isoMinimum(),
        c.isoMaximum(),
        c.slowestShutterSeconds(),
        c.fastestShutterSeconds(),
        base.exposureModes(),
        base.focusModes(),
        areas,
        metering,
        stabilisation(c.stabilisation()),
        base.supportsRaw(),
        base.supportsBracketing() || CameraInput.has(c.bracketing()));
  }

  private static LensSpec userLens(LensInput l, String mount) {
    return new LensSpec(
        nameOr(l.name(), USER_LENS_NAME),
        SpecSource.USER_INPUT,
        mount,
        l.focalLengthMinimumMm(),
        l.focalLengthMaximumMm(),
        l.maximumApertureWide(),
        l.maximumApertureTele(),
        l.minimumAperture(),
        stabilisation(l.stabilisation()));
  }

  /** The request's own checks cover these; this is a safety net, not the normal path. */
  private static EquipmentProfile consistent(
      java.util.function.Supplier<EquipmentProfile> build, String field) {
    try {
      return build.get();
    } catch (IllegalArgumentException e) {
      throw ApiException.validation(field, "The equipment values aren't consistent.");
    }
  }

  private static Stabilisation stabilisation(StabilisationInput input) {
    return input == null ? Stabilisation.UNKNOWN : input.toStabilisation();
  }

  private static String nameOr(String name, String fallback) {
    return name == null || name.isBlank() ? fallback : name.strip();
  }
}
