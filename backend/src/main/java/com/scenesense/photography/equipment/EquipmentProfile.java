package com.scenesense.photography.equipment;

/**
 * A camera with the lens on it.
 *
 * @param details what a catalogue entry adds beyond the specifications: values filled from the
 *     generic floor, crop mode, the electronic shutter; {@link EquipmentDetails#NONE} otherwise
 */
public record EquipmentProfile(CameraSpec camera, LensSpec lens, EquipmentDetails details) {

  public EquipmentProfile {
    CameraSpec.require(camera != null && lens != null, "camera and lens are required");
    details = details == null ? EquipmentDetails.NONE : details;
  }

  public EquipmentProfile(CameraSpec camera, LensSpec lens) {
    this(camera, lens, EquipmentDetails.NONE);
  }
}
