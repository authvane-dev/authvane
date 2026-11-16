package com.company.uaa.dto.signingkey;

import com.company.uaa.model.enums.SigningKeyStatus;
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
public class SigningKeyResponse {
    private UUID id;
    private UUID appId;
    private String kid;
    private String algorithm;
    private String publicKey;
    private SigningKeyStatus status;
    private Instant activatedAt;
    private Instant retiredAt;
    private Instant createdAt;
    private Instant updatedAt;
    private String createdBy;
    private String updatedBy;
}
