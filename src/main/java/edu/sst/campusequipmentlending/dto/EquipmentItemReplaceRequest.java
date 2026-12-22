package edu.sst.campusequipmentlending.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.Set;

public record EquipmentItemReplaceRequest(
        @NotBlank(message = "Asset name is required")
        @Size(max = 150, message = "Asset name must be at most 150 characters")
        String assetName,

        @Size(max = 80, message = "Asset tag must be at most 80 characters")
        String assetTag,

        @Size(max = 1000, message = "Description must be at most 1000 characters")
        String description,

        Set<String> tags,

        @NotNull(message = "Owner desk ID is required")
        Long ownerId,

        Long categoryId,

        Boolean retired
) {
}
