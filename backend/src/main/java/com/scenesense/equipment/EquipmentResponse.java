package com.scenesense.equipment;

import com.scenesense.equipment.EquipmentResolver.LensView;
import com.scenesense.equipment.EquipmentResolver.PartView;
import com.scenesense.recommendation.CreateRecommendationRequest.CameraInput;
import com.scenesense.recommendation.CreateRecommendationRequest.LensInput;
import java.time.Instant;
import java.util.List;
import java.util.stream.IntStream;

/**
 * A saved kit as sent to clients. Each part says how it reads now: its name, where its values come
 * from, and whether it can be used, since a catalogue entry can be hidden where unverified entries
 * aren't shown (PHASE-4-PLAN §14.1 S4).
 */
public record EquipmentResponse(
    String id,
    String nickname,
    boolean isDefault,
    CameraDto camera,
    List<LensDto> lenses,
    int catalogueVersionAtSave,
    Instant createdAt,
    Instant updatedAt) {

  /**
   * @param source {@code MANUFACTURER_VERIFIED}, {@code MANUFACTURER_UNVERIFIED} or {@code
   *     USER_INPUT}; null when the catalogue entry isn't available
   */
  public record CameraDto(
      String catalogueId, CameraInput userEntered, String name, String source, boolean available) {}

  /**
   * @param index the lens's position in the kit, which recommendations name as {@code lensIndex}
   * @param cropMode the camera crops the frame for this lens
   * @param focalLengthMinimumMm the lens's focal range, so a client can ask for a focal length;
   *     null when the catalogue entry isn't available
   */
  public record LensDto(
      int index,
      String catalogueId,
      LensInput userEntered,
      String name,
      String source,
      boolean available,
      boolean cropMode,
      Double focalLengthMinimumMm,
      Double focalLengthMaximumMm) {}

  static EquipmentResponse from(UserEquipment kit, EquipmentResolver resolver) {
    PartView camera = resolver.describe(kit.camera());
    return new EquipmentResponse(
        kit.id(),
        kit.nickname(),
        kit.defaultKit(),
        new CameraDto(
            kit.camera().catalogueId(),
            kit.camera().userEntered(),
            camera.name(),
            camera.source() == null ? null : camera.source().name(),
            camera.available()),
        IntStream.range(0, kit.lenses().size())
            .mapToObj(i -> {
              var part = kit.lenses().get(i);
              LensView lens = resolver.describe(kit.camera(), part);
              return new LensDto(
                  i,
                  part.catalogueId(),
                  part.userEntered(),
                  lens.name(),
                  lens.source() == null ? null : lens.source().name(),
                  camera.available() && lens.available(),
                  lens.cropMode(),
                  lens.focalLengthMinimumMm(),
                  lens.focalLengthMaximumMm());
            })
            .toList(),
        kit.catalogueVersionAtSave(),
        kit.createdAt(),
        kit.updatedAt());
  }
}
