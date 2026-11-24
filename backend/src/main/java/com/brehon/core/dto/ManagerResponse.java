package com.brehon.core.dto;

import com.brehon.core.model.AppMembershipStatus;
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
