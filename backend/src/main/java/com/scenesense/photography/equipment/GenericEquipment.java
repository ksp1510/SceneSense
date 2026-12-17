package com.scenesense.photography.equipment;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * The versioned generic equipment data: the profiles, the capabilities assumed for equipment the
 * user enters themselves, and the written reason for each assumed value.
 *
 * @param baseCapabilities what every current interchangeable-lens camera offers; the starting point
 *     for user-entered equipment, which adds what the user says their camera has
 * @param basis the reason for each conservative value, shown in documentation and reviews
 */
public record GenericEquipment(
    int version, Capabilities baseCapabilities, List<Basis> basis, List<GenericProfile> profiles) {

  public record Capabilities(
      Set<ExposureMode> exposureModes,
      Set<FocusMode> focusModes,
      Set<FocusArea> focusAreas,
      Set<MeteringMode> meteringModes,
      boolean supportsRaw,
      boolean supportsBracketing) {

    public Capabilities {
      CameraSpec.require(
          exposureModes != null && !exposureModes.isEmpty(), "exposureModes is required");
      CameraSpec.require(focusModes != null && !focusModes.isEmpty(), "focusModes is required");
      CameraSpec.require(focusAreas != null && !focusAreas.isEmpty(), "focusAreas is required");
      CameraSpec.require(
          meteringModes != null && !meteringModes.isEmpty(), "meteringModes is required");
      exposureModes = CameraSpec.enumSet(exposureModes);
      focusModes = CameraSpec.enumSet(focusModes);
      focusAreas = CameraSpec.enumSet(focusAreas);
      meteringModes = CameraSpec.enumSet(meteringModes);
    }
  }

  public record Basis(String value, String reason) {
    public Basis {
      CameraSpec.require(
          value != null && !value.isBlank() && reason != null && !reason.isBlank(),
          "a basis entry needs a value and a reason");
    }
  }

  public GenericEquipment {
    CameraSpec.require(version >= 1, "version must be at least 1");
    CameraSpec.require(baseCapabilities != null, "baseCapabilities is required");
    CameraSpec.require(basis != null && !basis.isEmpty(), "basis is required");
    CameraSpec.require(profiles != null && !profiles.isEmpty(), "at least one profile is required");
    basis = List.copyOf(basis);
    profiles = List.copyOf(profiles);
    Set<String> ids = new HashSet<>();
    for (GenericProfile profile : profiles) {
      CameraSpec.require(ids.add(profile.id()), "duplicate profile id " + profile.id());
    }
  }

  public Optional<GenericProfile> profile(String id) {
    return profiles.stream().filter(p -> p.id().equals(id)).findFirst();
  }
}
