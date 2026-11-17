package com.company.uaa.mapper;

import com.company.uaa.dto.token.RefreshTokenResponse;
import com.company.uaa.model.entity.RefreshToken;
import org.springframework.stereotype.Service;

@Service
public class RefreshTokenMapper implements BaseMapper<RefreshToken, RefreshTokenResponse> {

    @Override
    public RefreshToken toEntity(RefreshTokenResponse response) {
        if (response == null) {
            return null;
        }
        RefreshToken token = new RefreshToken();
        token.setId(response.getId());
        token.setFamilyId(response.getFamilyId());
        token.setExpiresAt(response.getExpiresAt());
        token.setUsedAt(response.getUsedAt());
        token.setRevokedAt(response.getRevokedAt());
        token.setRevokedReason(response.getRevokedReason());
        token.setCreatedAt(response.getCreatedAt());
        return token;
    }

    @Override
    public RefreshTokenResponse toDTO(RefreshToken token) {
        if (token == null) {
            return null;
        }
        return RefreshTokenResponse.builder()
                .id(token.getId())
                .familyId(token.getFamilyId())
                .userId(token.getUser() != null ? token.getUser().getId() : null)
                .appManagerId(token.getAppManager() != null ? token.getAppManager().getId() : null)
                .appId(token.getApp() != null ? token.getApp().getId() : null)
                .tenantId(token.getTenant() != null ? token.getTenant().getId() : null)
                .clientId(token.getClient() != null ? token.getClient().getId() : null)
                .expiresAt(token.getExpiresAt())
                .usedAt(token.getUsedAt())
                .revokedAt(token.getRevokedAt())
                .revokedReason(token.getRevokedReason())
                .createdAt(token.getCreatedAt())
                .build();
    }

    @Override
    public RefreshTokenResponse toResponse(RefreshToken token) {
        return toDTO(token);
    }
}
