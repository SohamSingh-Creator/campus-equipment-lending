package edu.sst.campusequipmentlending.dto;

import java.time.Instant;
import java.util.Set;

public record EquipmentItemResponse(
        Long id,
        String assetName,
        String description,
        Set<String> tags,
        Long ownerId,
        String ownerDeskName,
        Instant createdAt,
        Instant updatedAt
) {
}
