package edu.sst.campusequipmentlending.dto;

import java.time.Instant;
import java.util.Set;

public record LendingDeskProfileResponse(
        Long id,
        String deskName,
        String email,
        String equipmentSummary,
        Set<String> tags,
        Instant createdAt,
        Instant updatedAt
) {
}
