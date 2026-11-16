package com.company.uaa.dto.token;

import com.company.uaa.model.enums.VerificationTokenType;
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
public class VerificationTokenResponse {
    private UUID id;
    private VerificationTokenType tokenType;
    private UUID userId;
    private UUID appManagerId;
    private Instant expiresAt;
    private Instant usedAt;
    private Instant createdAt;
}
