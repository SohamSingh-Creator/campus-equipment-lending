package edu.sst.campusequipmentlending.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.Set;

public record LendingDeskProfileReplaceRequest(
        @NotBlank(message = "Desk name is required")
        @Size(max = 150, message = "Desk name must be at most 150 characters")
        String deskName,

        @NotBlank(message = "Contact email is required")
        @Email(message = "Contact email must be a valid email address")
        @Size(max = 255, message = "Contact email must be at most 255 characters")
        String email,

        @Size(max = 1000, message = "Equipment summary must be at most 1000 characters")
        String equipmentSummary,

        Set<String> tags
) {
}
