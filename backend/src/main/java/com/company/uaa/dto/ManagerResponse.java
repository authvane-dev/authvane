package com.company.uaa.dto;

import com.company.uaa.model.AppMembershipStatus;
import java.time.Instant;
import java.util.UUID;
import lombok.Builder;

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
        UUID invitedById) {}
