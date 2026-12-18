package com.scenesense.equipment;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.scenesense.recommendation.CreateRecommendationRequest.CameraInput;
import com.scenesense.recommendation.CreateRecommendationRequest.LensInput;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * A kit the user saved: one camera and its lenses (PHASE-4-PLAN §6.1, §14). Catalogue parts are
 * stored by id, never as copied values, so a corrected entry reaches every kit that uses it.
 *
 * @param nicknameKey the nickname lower-cased, for the per-user uniqueness index
 * @param defaultKit the user's default; at most one per user (a partial unique index)
 * @param catalogueVersionAtSave the catalogue index version when the kit was last saved
 */
@Document("user_equipment")
public record UserEquipment(
    @Id String id,
    String userId,
    String nickname,
    String nicknameKey,
    CameraPart camera,
    List<LensPart> lenses,
    boolean defaultKit,
    int catalogueVersionAtSave,
    Instant createdAt,
    Instant updatedAt) {

  /** A camera from the catalogue, or one the user describes. */
  public record CameraPart(
      @Size(max = 64, message = "Catalogue id must be at most 64 characters.") String catalogueId,
      @Valid CameraInput userEntered) {

    @JsonIgnore
    @AssertTrue(message = "Choose a camera from the catalogue, or describe your own.")
    public boolean isOneSource() {
      return (catalogueId == null || catalogueId.isBlank()) != (userEntered == null);
    }

    @JsonIgnore
    public boolean fromCatalogue() {
      return userEntered == null;
    }
  }

  /** A lens from the catalogue, or one the user describes. */
  public record LensPart(
      @Size(max = 64, message = "Catalogue id must be at most 64 characters.") String catalogueId,
      @Valid LensInput userEntered) {

    @JsonIgnore
    @AssertTrue(message = "Choose a lens from the catalogue, or describe your own.")
    public boolean isOneSource() {
      return (catalogueId == null || catalogueId.isBlank()) != (userEntered == null);
    }

    @JsonIgnore
    public boolean fromCatalogue() {
      return userEntered == null;
    }
  }
}
