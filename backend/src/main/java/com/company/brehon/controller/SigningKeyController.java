package com.company.brehon.controller;

import com.company.brehon.dto.PagedResponse;
import com.company.brehon.dto.SigningKeyResponse;
import com.company.brehon.model.SigningKey;
import com.company.brehon.repository.SigningKeyRepository;
import com.company.brehon.service.SigningKeyService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/apps/{appId}/signing-keys")
@RequiredArgsConstructor
@Tag(
        name = "Signing Keys Management",
        description = "Endpoints for viewing and rotating App signing keys")
public class SigningKeyController {

    private static final Sort SIGNING_KEYS_SORT = Sort.by("activatedAt").descending();

    private final SigningKeyRepository signingKeyRepository;
    private final SigningKeyService signingKeyService;

    @Access(AccessRule.APP_MEMBER)
    @GetMapping
    @Operation(summary = "List signing keys for an app")
    public ResponseEntity<PagedResponse<SigningKeyResponse>> listKeys(
            @PathVariable UUID appId, @PageableDefault(size = 20) Pageable pageable) {
        Pageable validatedPageable = PageRequests.fixedSort(pageable, SIGNING_KEYS_SORT);
        Page<SigningKey> page = signingKeyRepository.findByAppId(appId, validatedPageable);
        List<SigningKeyResponse> response =
                page.getContent().stream().map(this::toResponse).toList();

        return ResponseEntity.ok(PagedResponse.of(page, response));
    }

    @Access(AccessRule.APP_PRIMARY_OWNER)
    @PostMapping("/rotate")
    @Operation(summary = "Rotate active signing key for an app (Primary Owner only)")
    public ResponseEntity<SigningKeyResponse> rotateKey(@PathVariable UUID appId) {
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
