package com.company.brehon.dto;

import com.company.brehon.model.AppMembershipStatus;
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
