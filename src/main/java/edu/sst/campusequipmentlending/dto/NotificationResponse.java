package edu.sst.campusequipmentlending.dto;

import edu.sst.campusequipmentlending.entity.NotificationType;

import java.time.Instant;

public record NotificationResponse(
        Long id,
        Long loanRequestId,
        NotificationType type,
        String title,
        String message,
        boolean read,
        Instant createdAt
) {
}
