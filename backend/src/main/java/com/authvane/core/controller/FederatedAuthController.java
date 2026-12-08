package com.authvane.core.controller;

import com.authvane.core.dto.IdentityProviderSummaryResponse;
import com.authvane.core.service.FederatedLoginService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.net.URI;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/{appSlug}/auth")
@RequiredArgsConstructor
@Tag(name = "Federated Auth", description = "Public federated sign-in endpoints")
public class FederatedAuthController {

    private final FederatedLoginService federatedLoginService;

    @Operation(summary = "List enabled identity providers for federated sign-in")
    @GetMapping("/providers")
    public ResponseEntity<List<IdentityProviderSummaryResponse>> listProviders(
            @PathVariable String appSlug, @RequestParam("client_id") String clientId) {
        return ResponseEntity.ok(federatedLoginService.listEnabledProviders(appSlug, clientId));
    }

    @Operation(summary = "Start federated OIDC sign-in authorization flow")
    @GetMapping("/federated/{providerAlias}/authorize")
    public ResponseEntity<Void> authorize(
            @PathVariable String appSlug,
            @PathVariable String providerAlias,
            @RequestParam(value = "client_id", required = false) String clientId,
            @RequestParam(value = "redirect_uri", required = false) String redirectUri,
            @RequestParam(value = "code_challenge", required = false) String codeChallenge,
            @RequestParam(value = "code_challenge_method", required = false)
                    String codeChallengeMethod,
            @RequestParam(value = "state", required = false) String state,
            @RequestParam(value = "tenant_slug", required = false) String tenantSlug) {
        URI location =
                federatedLoginService.authorize(
                        appSlug,
                        providerAlias,
                        clientId,
                        redirectUri,
                        codeChallenge,
                        codeChallengeMethod,
                        state,
                        tenantSlug);
        return redirectResponse(location);
    }

    @Operation(summary = "Handle OIDC callback from external identity provider")
    @GetMapping("/federated/{providerAlias}/callback")
    public ResponseEntity<Void> callback(
            @PathVariable String appSlug,
            @PathVariable String providerAlias,
            @RequestParam(value = "code", required = false) String code,
            @RequestParam(value = "state", required = false) String state,
            @RequestParam(value = "error", required = false) String error,
            @RequestParam(value = "error_description", required = false) String errorDescription) {
        URI location =
                federatedLoginService.callback(
                        appSlug, providerAlias, code, state, error, errorDescription);
        return redirectResponse(location);
    }

    private static ResponseEntity<Void> redirectResponse(URI location) {
        return ResponseEntity.status(HttpStatus.FOUND)
                .location(location)
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.PRAGMA, "no-cache")
                .header("Referrer-Policy", "no-referrer")
                .build();
    }
}
