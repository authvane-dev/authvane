package com.company.uaa.dto.token;

import com.company.uaa.model.enums.RevocationReason;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RefreshTokenResponse {
    private UUID id;
    private UUID familyId;
    private UUID userId;
    private UUID appManagerId;
    private UUID appId;
    private UUID tenantId;
    private UUID clientId;
    private Instant expiresAt;
    private Instant usedAt;
    private Instant revokedAt;
    private RevocationReason revokedReason;
    private Instant createdAt;
}
