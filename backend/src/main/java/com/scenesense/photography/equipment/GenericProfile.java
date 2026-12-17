package com.scenesense.photography.equipment;

/**
 * A generic camera-and-lens profile for a class of equipment, used when the user's exact model
 * isn't known (PROJECT-INSTRUCTIONS §5). Its values are conservative floors, not a product's
 * specification: see {@code photography/equipment/generic.v1.json} for the reason behind each.
 *
 * @param id stable identifier, sent by clients
 */
public record GenericProfile(
    String id, String name, String description, CameraSpec camera, LensSpec lens) {

  public GenericProfile {
    CameraSpec.require(id != null && id.matches("[a-z0-9-]{3,60}"), "id is invalid");
    CameraSpec.require(name != null && !name.isBlank(), "name is required");
    CameraSpec.require(description != null && !description.isBlank(), "description is required");
    CameraSpec.require(camera != null && lens != null, "camera and lens are required");
    CameraSpec.require(
        camera.source() == SpecSource.GENERIC && lens.source() == SpecSource.GENERIC,
        "a generic profile's camera and lens must have source GENERIC");
  }

  public EquipmentProfile equipment() {
    return new EquipmentProfile(camera, lens);
  }
}
