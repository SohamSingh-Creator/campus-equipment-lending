package edu.sst.campusequipmentlending.dto;

import jakarta.validation.constraints.Size;

import java.util.Set;

/**
 * Partial update DTO for EquipmentItem.
 * Any field set to {@code null} (omitted or explicit null in JSON) is ignored,
 * preserving the existing persisted value.
 */
public record EquipmentItemPatchRequest(
        @Size(max = 150, message = "Asset name must be at most 150 characters")
        String assetName,

        @Size(max = 80, message = "Asset tag must be at most 80 characters")
        String assetTag,

        @Size(max = 1000, message = "Description must be at most 1000 characters")
        String description,

        Set<String> tags,

        Long ownerId,

        Long categoryId,

        Boolean retired
) {
}
