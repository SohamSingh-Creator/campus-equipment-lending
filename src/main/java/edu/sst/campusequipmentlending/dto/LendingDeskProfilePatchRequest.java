package edu.sst.campusequipmentlending.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;

import java.util.Set;

/**
 * Partial update DTO for LendingDeskProfile.
 * Any field set to {@code null} (omitted or explicit null in JSON) is ignored,
 * preserving the existing persisted value.
 */
public record LendingDeskProfilePatchRequest(
        @Size(max = 150, message = "Desk name must be at most 150 characters")
        String deskName,

        @Email(message = "Contact email must be a valid email address")
        @Size(max = 255, message = "Contact email must be at most 255 characters")
        String email,

        @Size(max = 1000, message = "Equipment summary must be at most 1000 characters")
        String equipmentSummary,

        Set<String> tags
) {
}
