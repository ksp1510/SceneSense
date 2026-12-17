package com.scenesense.photography.equipment;

/** A camera with the lens on it. */
public record EquipmentProfile(CameraSpec camera, LensSpec lens) {

  public EquipmentProfile {
    CameraSpec.require(camera != null && lens != null, "camera and lens are required");
  }
}
