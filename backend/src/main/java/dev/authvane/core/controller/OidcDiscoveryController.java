package dev.authvane.core.controller;

import dev.authvane.core.config.AuthvaneProperties;
import dev.authvane.core.dto.OidcDiscoveryResponse;
import dev.authvane.core.model.App;
import dev.authvane.core.model.AppStatus;
import dev.authvane.core.repository.AppRepository;
import dev.authvane.core.service.IssuerUriService;
import dev.authvane.core.service.ReservedNames;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "OIDC Discovery", description = "OpenID Connect discovery metadata endpoints")
@RestController
@RequiredArgsConstructor
@SecurityRequirements
public class OidcDiscoveryController {

    private static final List<String> SCOPES_SUPPORTED = List.of("openid", "email", "profile");
    private static final List<String> CLAIMS_SUPPORTED =
            List.of(
                    "sub",
                    "iss",
                    "aud",
                    "exp",
                    "iat",
                    "auth_time",
                    "nonce",
                    "tenant_id",
                    "email",
                    "email_verified",
                    "name",
                    "given_name",
                    "family_name");
    private static final List<String> SUBJECT_TYPES_SUPPORTED = List.of("public");
    private static final List<String> ID_TOKEN_SIGNING_ALGS = List.of("RS256");

    private final AppRepository appRepository;
    private final IssuerUriService issuerUriService;
    private final AuthvaneProperties authvaneProperties;

    @Operation(
            summary = "Get app OpenID Connect discovery document",
            description =
                    "Returns OpenID Connect provider metadata for a specific active application")
    @GetMapping(
            value = "/{appSlug}/.well-known/openid-configuration",
            produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<OidcDiscoveryResponse> getAppDiscovery(
            @PathVariable("appSlug") String appSlug) {
        if (ReservedNames.PLATFORM.equalsIgnoreCase(appSlug)) {
            throw new ApiException(ErrorCode.NOT_FOUND, "App not found: " + appSlug);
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

        String issuer = issuerUriService.forApp(app.getSlug());
        String baseUrl = normalizeBaseUrl(authvaneProperties.getPublicBaseUrl());

        OidcDiscoveryResponse body =
                new OidcDiscoveryResponse(
                        issuer,
                        issuer + "/.well-known/jwks.json",
                        baseUrl + "/v1/" + app.getSlug() + "/account/userinfo",
                        baseUrl + "/v1/" + app.getSlug() + "/auth/token",
                        SCOPES_SUPPORTED,
                        CLAIMS_SUPPORTED,
                        SUBJECT_TYPES_SUPPORTED,
                        ID_TOKEN_SIGNING_ALGS);

        CacheControl cacheControl =
                CacheControl.maxAge(authvaneProperties.getOidc().getDiscoveryCacheMaxAge())
                        .cachePublic();

        return ResponseEntity.ok().cacheControl(cacheControl).body(body);
    }

    private static String normalizeBaseUrl(String baseUrl) {
        if (baseUrl == null || baseUrl.isBlank()) {
            return "http://localhost:8080";
        }
        String normalized = baseUrl.trim();
        while (normalized.endsWith("/")) {
            normalized = normalized.substring(0, normalized.length() - 1);
        }
        return normalized;
    }
}
