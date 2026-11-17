package com.company.uaa.controller.management;

import com.company.uaa.config.security.AppManagerPrincipal;
import com.company.uaa.dto.common.PagedResponse;
import com.company.uaa.dto.tenant.CreateTenantRequest;
import com.company.uaa.dto.tenant.TenantResponse;
import com.company.uaa.dto.tenant.TenantSummaryResponse;
import com.company.uaa.dto.tenant.UpdateTenantRequest;
import com.company.uaa.dto.tenant.UpdateTenantSettingsRequest;
import com.company.uaa.service.tenant.TenantManagementService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/apps/{appId}/tenants")
@RequiredArgsConstructor
@Tag(
        name = "Tenant Management",
        description = "Endpoints for managing tenants, isolation, and role defaults")
@SecurityRequirement(name = "bearerAuth")
@PreAuthorize("isAuthenticated()")
public class TenantController {

    private final TenantManagementService tenantManagementService;
    private final com.company.uaa.service.access.TenantAccessGuardService tenantAccessGuard;

    @GetMapping
    @Operation(summary = "List tenants for an application with pagination and search")
    public ResponseEntity<PagedResponse<TenantSummaryResponse>> listTenants(
            @PathVariable UUID appId,
            @RequestParam(required = false) String query,
            @PageableDefault(size = 20) Pageable pageable,
            @AuthenticationPrincipal AppManagerPrincipal principal) {
        requireAppManagerPrincipal(principal);
        return ResponseEntity.ok(
                tenantManagementService.listTenants(
                        appId, principal.appManagerId(), query, pageable));
    }

    @PostMapping
    @Operation(summary = "Create a new tenant under an application")
    public ResponseEntity<TenantResponse> createTenant(
            @PathVariable UUID appId,
            @Valid @RequestBody CreateTenantRequest request,
            @AuthenticationPrincipal AppManagerPrincipal principal) {
        requireAppManagerPrincipal(principal);
        TenantResponse response =
                tenantManagementService.createTenant(appId, principal.appManagerId(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/{tenantId}")
    @Operation(summary = "Get tenant details by ID")
    public ResponseEntity<TenantResponse> getTenant(
            @PathVariable UUID appId, @PathVariable UUID tenantId) {
        tenantAccessGuard.require(appId, tenantId);
        return ResponseEntity.ok(tenantManagementService.getTenant(appId, tenantId));
    }

    @PatchMapping("/{tenantId}")
    @Operation(summary = "Update tenant name, self-registration, or default role")
    public ResponseEntity<TenantResponse> updateTenant(
            @PathVariable UUID appId,
            @PathVariable UUID tenantId,
            @Valid @RequestBody UpdateTenantRequest request,
            @AuthenticationPrincipal AppManagerPrincipal principal) {
        requireAppManagerPrincipal(principal);
        return ResponseEntity.ok(
                tenantManagementService.updateTenant(
                        appId, principal.appManagerId(), tenantId, request));
    }

    @PatchMapping("/{tenantId}/settings")
    @Operation(
            summary = "Update tenant self-registration settings and default role",
            operationId = "updateTenantSettings")
    public ResponseEntity<TenantResponse> updateTenantSettings(
            @PathVariable UUID appId,
            @PathVariable UUID tenantId,
            @Valid @RequestBody UpdateTenantSettingsRequest request) {
        tenantAccessGuard.require(appId, tenantId);
        return ResponseEntity.ok(
                tenantManagementService.updateTenantSettings(appId, tenantId, request));
    }

    @PostMapping("/{tenantId}/disable")
    @Operation(summary = "Disable tenant and revoke all tenant refresh tokens")
    public ResponseEntity<Void> disableTenant(
            @PathVariable UUID appId,
            @PathVariable UUID tenantId,
            @AuthenticationPrincipal AppManagerPrincipal principal) {
        requireAppManagerPrincipal(principal);
        tenantManagementService.disableTenant(appId, principal.appManagerId(), tenantId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{tenantId}/enable")
    @Operation(summary = "Enable an inactive tenant")
    public ResponseEntity<Void> enableTenant(
            @PathVariable UUID appId,
            @PathVariable UUID tenantId,
            @AuthenticationPrincipal AppManagerPrincipal principal) {
        requireAppManagerPrincipal(principal);
        tenantManagementService.enableTenant(appId, principal.appManagerId(), tenantId);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{tenantId}")
    @Operation(summary = "Delete an inactive tenant and all its associated data")
    public ResponseEntity<Void> deleteTenant(
            @PathVariable UUID appId,
            @PathVariable UUID tenantId,
            @AuthenticationPrincipal AppManagerPrincipal principal) {
        requireAppManagerPrincipal(principal);
        tenantManagementService.deleteTenant(appId, principal.appManagerId(), tenantId);
        return ResponseEntity.noContent().build();
    }

    private void requireAppManagerPrincipal(AppManagerPrincipal principal) {
        if (principal == null) {
            throw new com.company.uaa.controller.error.ApiException(
                    com.company.uaa.controller.error.ErrorCode.FORBIDDEN,
                    "App Manager privilege required");
        }
    }
}
