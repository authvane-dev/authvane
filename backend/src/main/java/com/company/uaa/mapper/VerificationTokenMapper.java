package com.company.uaa.mapper;

import com.company.uaa.dto.token.VerificationTokenResponse;
import com.company.uaa.model.entity.VerificationToken;
import org.springframework.stereotype.Service;

@Service
public class VerificationTokenMapper
        implements BaseMapper<VerificationToken, VerificationTokenResponse> {

    @Override
    public VerificationToken toEntity(VerificationTokenResponse response) {
        if (response == null) {
            return null;
        }
        VerificationToken token = new VerificationToken();
        token.setId(response.getId());
        token.setTokenType(response.getTokenType());
        token.setExpiresAt(response.getExpiresAt());
        token.setUsedAt(response.getUsedAt());
        token.setCreatedAt(response.getCreatedAt());
        return token;
    }

    @Override
    public VerificationTokenResponse toDTO(VerificationToken token) {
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

    @Override
    public VerificationTokenResponse toResponse(VerificationToken token) {
        return toDTO(token);
    }
}
