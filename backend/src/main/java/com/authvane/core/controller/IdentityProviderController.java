package com.authvane.core.controller;

import com.authvane.core.config.security.AppManagerPrincipal;
import com.authvane.core.dto.CreateIdentityProviderRequest;
import com.authvane.core.dto.IdentityProviderDiscoveryRequest;
import com.authvane.core.dto.IdentityProviderDiscoveryResponse;
import com.authvane.core.dto.IdentityProviderResponse;
import com.authvane.core.dto.PagedResponse;
import com.authvane.core.dto.UpdateIdentityProviderRequest;
import com.authvane.core.service.AppAccessGuardService;
import com.authvane.core.service.IdentityProviderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/apps/{appId}/identity-providers")
@RequiredArgsConstructor
@Tag(
        name = "Identity Provider Management",
        description = "Endpoints for managing external OIDC identity providers of an application")
public class IdentityProviderController {

    private static final Sort PROVIDERS_SORT = Sort.by("createdAt").ascending();

    private final AppAccessGuardService appAccessGuard;
    private final IdentityProviderService identityProviderService;

    @Access(AccessRule.APP_MEMBER)
    @GetMapping
    @Operation(
            summary = "List all identity providers of an application",
            operationId = "listIdentityProviders")
    @ApiResponse(responseCode = "200", description = "Identity providers listed")
    public ResponseEntity<PagedResponse<IdentityProviderResponse>> listIdentityProviders(
            @PathVariable("appId") UUID appId, @PageableDefault(size = 20) Pageable pageable) {
        Pageable validatedPageable = PageRequests.fixedSort(pageable, PROVIDERS_SORT);
        return ResponseEntity.ok(
                identityProviderService.listProviders(appId, validatedPageable));
    }

    @Access(AccessRule.APP_MEMBER)
    @GetMapping("/{providerId}")
    @Operation(
            summary = "Get an identity provider by ID",
            operationId = "getIdentityProvider")
    @ApiResponse(responseCode = "200", description = "Identity provider found")
    @ApiResponse(responseCode = "404", description = "Identity provider not found")
    public ResponseEntity<IdentityProviderResponse> getIdentityProvider(
            @PathVariable("appId") UUID appId, @PathVariable("providerId") UUID providerId) {
        return ResponseEntity.ok(identityProviderService.getProvider(appId, providerId));
    }

    @Access(AccessRule.APP_MEMBER)
    @PostMapping
    @Operation(
            summary = "Create an identity provider for an application",
            operationId = "createIdentityProvider")
    @ApiResponse(responseCode = "201", description = "Identity provider created")
    @ApiResponse(responseCode = "400", description = "Invalid request")
    @ApiResponse(responseCode = "409", description = "Identity provider alias already exists")
    public ResponseEntity<IdentityProviderResponse> createIdentityProvider(
            @PathVariable("appId") UUID appId,
            @Valid @RequestBody CreateIdentityProviderRequest request) {
        AppManagerPrincipal principal = appAccessGuard.getCurrentAppManagerPrincipal();
        IdentityProviderResponse response =
                identityProviderService.createProvider(
                        appId, principal.appManagerId(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @Access(AccessRule.APP_MEMBER)
    @PatchMapping("/{providerId}")
    @Operation(
            summary = "Update an identity provider",
            operationId = "updateIdentityProvider")
    @ApiResponse(responseCode = "200", description = "Identity provider updated")
    @ApiResponse(responseCode = "400", description = "Invalid request")
    @ApiResponse(responseCode = "404", description = "Identity provider not found")
    public ResponseEntity<IdentityProviderResponse> updateIdentityProvider(
            @PathVariable("appId") UUID appId,
            @PathVariable("providerId") UUID providerId,
            @Valid @RequestBody UpdateIdentityProviderRequest request) {
        AppManagerPrincipal principal = appAccessGuard.getCurrentAppManagerPrincipal();
        IdentityProviderResponse response =
                identityProviderService.updateProvider(
                        appId, principal.appManagerId(), providerId, request);
        return ResponseEntity.ok(response);
    }

    @Access(AccessRule.APP_MEMBER)
    @PostMapping("/discovery")
    @Operation(
            summary = "Load OpenID Connect discovery metadata for an issuer",
            operationId = "discoverIdentityProvider")
    @ApiResponse(responseCode = "200", description = "Discovery metadata loaded")
    @ApiResponse(responseCode = "400", description = "Invalid issuer or discovery failure")
    public ResponseEntity<IdentityProviderDiscoveryResponse> discover(
            @PathVariable("appId") UUID appId,
            @Valid @RequestBody IdentityProviderDiscoveryRequest request) {
        return ResponseEntity.ok(identityProviderService.discover(appId, request));
    }

    @Access(AccessRule.APP_MEMBER)
    @DeleteMapping("/{providerId}")
    @Operation(
            summary = "Delete an identity provider",
            operationId = "deleteIdentityProvider")
    @ApiResponse(responseCode = "204", description = "Identity provider deleted")
    @ApiResponse(responseCode = "404", description = "Identity provider not found")
    @ApiResponse(responseCode = "409", description = "Identity provider has linked users")
    public ResponseEntity<Void> deleteIdentityProvider(
            @PathVariable("appId") UUID appId, @PathVariable("providerId") UUID providerId) {
        AppManagerPrincipal principal = appAccessGuard.getCurrentAppManagerPrincipal();
        identityProviderService.deleteProvider(appId, principal.appManagerId(), providerId);
        return ResponseEntity.noContent().build();
    }
}
