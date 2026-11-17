package com.company.uaa.mapper;

import com.company.uaa.dto.signingkey.SigningKeyResponse;
import com.company.uaa.model.entity.SigningKey;
import org.springframework.stereotype.Service;

@Service
public class SigningKeyMapper implements BaseMapper<SigningKey, SigningKeyResponse> {

    @Override
    public SigningKey toEntity(SigningKeyResponse response) {
        if (response == null) {
            return null;
        }
        SigningKey signingKey = new SigningKey();
        signingKey.setId(response.getId());
        signingKey.setKid(response.getKid());
        signingKey.setAlgorithm(response.getAlgorithm());
        signingKey.setPublicKey(response.getPublicKey());
        signingKey.setStatus(response.getStatus());
        signingKey.setActivatedAt(response.getActivatedAt());
        signingKey.setRetiredAt(response.getRetiredAt());
        signingKey.setCreatedAt(response.getCreatedAt());
        signingKey.setUpdatedAt(response.getUpdatedAt());
        signingKey.setCreatedBy(response.getCreatedBy());
        signingKey.setUpdatedBy(response.getUpdatedBy());
        return signingKey;
    }

    @Override
    public SigningKeyResponse toDTO(SigningKey signingKey) {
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

    @Override
    public SigningKeyResponse toResponse(SigningKey signingKey) {
        return toDTO(signingKey);
    }
}
