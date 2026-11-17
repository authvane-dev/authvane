package com.company.uaa.controller;

import com.company.uaa.controller.error.ApiException;
import com.company.uaa.controller.error.ErrorCode;
import com.company.uaa.model.entity.App;
import com.company.uaa.model.enums.AppStatus;
import com.company.uaa.repository.AppRepository;
import com.company.uaa.service.crypto.SigningKeyService;
import com.nimbusds.jose.jwk.RSAKey;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "JWKS", description = "JSON Web Key Set public key discovery endpoints")
@RestController
@RequiredArgsConstructor
public class JwksController {

    private final SigningKeyService signingKeyService;
    private final AppRepository appRepository;

    @Operation(
            summary = "Get platform JWKS",
            description = "Returns active and retiring public RSA keys for the platform")
    @GetMapping(
            value = "/platform/.well-known/jwks.json",
            produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Map<String, Object>> getPlatformJwks() {
        List<RSAKey> publishedKeys = signingKeyService.getPublishedKeys(null);
        Map<String, Object> jwks = buildJwksResponse(publishedKeys);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(300, TimeUnit.SECONDS).cachePublic())
                .body(jwks);
    }

    @Operation(
            summary = "Get app JWKS",
            description = "Returns active and retiring public RSA keys for a specific app")
    @GetMapping(
            value = "/{appSlug}/.well-known/jwks.json",
            produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Map<String, Object>> getAppJwks(@PathVariable("appSlug") String appSlug) {
        if ("platform".equalsIgnoreCase(appSlug)) {
            return getPlatformJwks();
        }

        App app =
                appRepository
                        .findBySlug(appSlug)
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                ErrorCode.NOT_FOUND, "App not found: " + appSlug));

        if (app.getStatus() != AppStatus.ACTIVE) {
            throw new ApiException(ErrorCode.NOT_FOUND, "App is not active: " + appSlug);
        }

        List<RSAKey> publishedKeys = signingKeyService.getPublishedKeys(app.getId());
        Map<String, Object> jwks = buildJwksResponse(publishedKeys);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(300, TimeUnit.SECONDS).cachePublic())
                .body(jwks);
    }

    private Map<String, Object> buildJwksResponse(List<RSAKey> keys) {
        List<Map<String, Object>> keyList =
                keys.stream().map(k -> k.toPublicJWK().toJSONObject()).toList();
        return Map.of("keys", keyList);
    }
}
