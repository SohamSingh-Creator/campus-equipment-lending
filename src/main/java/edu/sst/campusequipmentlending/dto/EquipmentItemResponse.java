package edu.sst.campusequipmentlending.dto;

import java.time.Instant;
import java.util.Set;

public record EquipmentItemResponse(
        Long id,
        String assetName,
        String assetTag,
        String description,
        Set<String> tags,
        Long ownerId,
        String ownerDeskName,
        Long categoryId,
        String categoryName,
        boolean retired,
        boolean hasImage,
        String imageUrl,
        Instant createdAt,
        Instant updatedAt
) {
}
