package com.scenesense.equipment;

import com.scenesense.equipment.UserEquipment.CameraPart;
import com.scenesense.equipment.UserEquipment.LensPart;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * Body of {@code POST /api/v1/equipment} and {@code PUT /api/v1/equipment/{id}}. The number of
 * lenses is checked against the configured limit in the service.
 *
 * @param isDefault make this the default kit; null keeps the current state (a new first kit is
 *     always the default)
 */
public record EquipmentRequest(
    @NotBlank(message = "Nickname is required.")
        @Size(max = 40, message = "Nickname must be at most 40 characters.")
        String nickname,
    @NotNull(message = "Camera is required.") @Valid CameraPart camera,
    @NotEmpty(message = "Add at least one lens.") @Size(max = 50, message = "Too many lenses.")
        List<@NotNull(message = "Lens is required.") @Valid LensPart> lenses,
    Boolean isDefault) {}
