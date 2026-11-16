package com.company.uaa.mapper;

import com.company.uaa.dto.token.VerificationTokenResponse;
import com.company.uaa.model.entity.VerificationToken;
import org.springframework.stereotype.Component;

@Component
public class VerificationTokenMapper {

    public VerificationTokenResponse toResponse(VerificationToken token) {
        if (token == null) {
            return null;
        }
        return VerificationTokenResponse.builder()
                .id(token.getId())
                .tokenType(token.getTokenType())
                .userId(token.getUser() != null ? token.getUser().getId() : null)
                .appManagerId(token.getAppManager() != null ? token.getAppManager().getId() : null)
                .expiresAt(token.getExpiresAt())
                .usedAt(token.getUsedAt())
                .createdAt(token.getCreatedAt())
                .build();
    }
}
