package edu.sst.campusequipmentlending.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record LoanRequestCreateRequest(
        @NotNull(message = "Equipment item ID is required")
        Long itemId,

        @NotNull(message = "Start date is required")
        LocalDate startDate,

        @NotNull(message = "End date is required")
        LocalDate endDate,

        @Size(max = 500, message = "Purpose must be at most 500 characters")
        String purpose
) {
}
