package edu.sst.campusequipmentlending.dto;

import edu.sst.campusequipmentlending.entity.Role;

import java.time.Instant;

public record UserResponse(
        Long id,
        String fullName,
        String email,
        Role role,
        Instant createdAt
) {
}
