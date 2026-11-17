package com.company.uaa.controller.management;

import com.company.uaa.dto.signingkey.SigningKeyResponse;
import com.company.uaa.model.entity.SigningKey;
import com.company.uaa.repository.SigningKeyRepository;
import com.company.uaa.service.access.AppAccessGuardService;
import com.company.uaa.service.crypto.SigningKeyService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/apps/{appId}/signing-keys")
@RequiredArgsConstructor
@Tag(name = "Signing Keys Management", description = "Endpoints for viewing and rotating App signing keys")
public class SigningKeyController {

    private final SigningKeyRepository signingKeyRepository;
    private final SigningKeyService signingKeyService;
    private final AppAccessGuardService appAccessGuard;

    @GetMapping
    @Operation(summary = "List signing keys for an app")
    public ResponseEntity<List<SigningKeyResponse>> listKeys(@PathVariable UUID appId) {
        appAccessGuard.requireMember(appId);

        List<SigningKey> keys = signingKeyRepository.findByAppId(appId);
        List<SigningKeyResponse> response = keys.stream()
                .map(this::toResponse)
                .toList();

        return ResponseEntity.ok(response);
    }

    @PostMapping("/rotate")
    @Operation(summary = "Rotate active signing key for an app (Primary Owner only)")
    public ResponseEntity<SigningKeyResponse> rotateKey(@PathVariable UUID appId) {
        appAccessGuard.requirePrimaryOwner(appId);

        SigningKey newKey = signingKeyService.rotate(appId);
        return ResponseEntity.ok(toResponse(newKey));
    }

    private SigningKeyResponse toResponse(SigningKey key) {
        return SigningKeyResponse.builder()
                .id(key.getId())
                .appId(key.getApp() != null ? key.getApp().getId() : null)
                .kid(key.getKid())
                .algorithm(key.getAlgorithm())
                .publicKey(key.getPublicKey())
                .status(key.getStatus())
                .activatedAt(key.getActivatedAt())
                .retiredAt(key.getRetiredAt())
                .createdAt(key.getCreatedAt())
                .updatedAt(key.getUpdatedAt())
                .createdBy(key.getCreatedBy())
                .updatedBy(key.getUpdatedBy())
                .build();
    }
}
