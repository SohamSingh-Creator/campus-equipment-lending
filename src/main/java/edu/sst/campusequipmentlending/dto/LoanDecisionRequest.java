package edu.sst.campusequipmentlending.dto;

import jakarta.validation.constraints.Size;

public record LoanDecisionRequest(
        @Size(max = 500, message = "Note must be at most 500 characters")
        String note
) {
}
