package com.company.uaa.mapper;

import com.company.uaa.dto.signingkey.SigningKeyResponse;
import com.company.uaa.model.entity.SigningKey;
import org.springframework.stereotype.Component;

@Component
public class SigningKeyMapper {

    public SigningKeyResponse toResponse(SigningKey signingKey) {
        if (signingKey == null) {
            return null;
        }
        return SigningKeyResponse.builder()
                .id(signingKey.getId())
                .appId(signingKey.getApp() != null ? signingKey.getApp().getId() : null)
                .kid(signingKey.getKid())
                .algorithm(signingKey.getAlgorithm())
                .publicKey(signingKey.getPublicKey())
                .status(signingKey.getStatus())
                .activatedAt(signingKey.getActivatedAt())
                .retiredAt(signingKey.getRetiredAt())
                .createdAt(signingKey.getCreatedAt())
                .updatedAt(signingKey.getUpdatedAt())
                .createdBy(signingKey.getCreatedBy())
                .updatedBy(signingKey.getUpdatedBy())
                .build();
    }
}
