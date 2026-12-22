package edu.sst.campusequipmentlending.dto;

import edu.sst.campusequipmentlending.entity.LoanStatus;

import java.time.Instant;
import java.time.LocalDate;

public record LoanRequestResponse(
        Long id,
        Long studentId,
        String studentName,
        String studentEmail,
        Long itemId,
        String itemAssetName,
        String itemAssetTag,
        LocalDate startDate,
        LocalDate endDate,
        LoanStatus status,
        String purpose,
        String staffNote,
        Long decidedById,
        String decidedByName,
        Instant decidedAt,
        Instant pickedUpAt,
        Instant returnedAt,
        Instant createdAt,
        Instant updatedAt
) {
}
