package com.company.uaa.dto.manager;

import com.company.uaa.model.enums.AppMembershipStatus;
import lombok.Builder;

import java.time.Instant;
import java.util.UUID;

@Builder
public record ManagerResponse(
        UUID id,
        UUID appManagerId,
        String email,
        String firstName,
        String lastName,
        AppMembershipStatus status,
        boolean primaryOwner,
        Instant invitedAt,
        UUID invitedById
) {
}
