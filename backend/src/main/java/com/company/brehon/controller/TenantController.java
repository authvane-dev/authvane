package com.company.brehon.controller;

import com.company.brehon.dto.CreateTenantRequest;
import com.company.brehon.dto.PagedResponse;
import com.company.brehon.dto.TenantResponse;
import com.company.brehon.dto.TenantSummaryResponse;
import com.company.brehon.dto.UpdateTenantRequest;
import com.company.brehon.dto.UpdateTenantSettingsRequest;
import com.company.brehon.service.AppAccessGuardService;
import com.company.brehon.service.TenantManagementService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/apps/{appId}/tenants")
@RequiredArgsConstructor
@Tag(
        name = "Tenant Management",
        description = "Endpoints for managing tenants, isolation, and role defaults")
@SecurityRequirement(name = "bearerAuth")
public class TenantController {

    private static final Set<String> ALLOWED_SORT_PROPERTIES = Set.of("name", "slug", "createdAt");

    private final TenantManagementService tenantManagementService;
    private final AppAccessGuardService appAccessGuard;

    @Access(AccessRule.APP_MEMBER)
    @GetMapping
    @Operation(summary = "List tenants for an application with pagination and search")
    public ResponseEntity<PagedResponse<TenantSummaryResponse>> listTenants(
            @PathVariable UUID appId,
            @RequestParam(required = false) String query,
            @PageableDefault(size = 20) Pageable pageable) {
        UUID managerId = appAccessGuard.getCurrentAppManagerPrincipal().appManagerId();
        Pageable validatedPageable = PageRequests.allowedSort(pageable, ALLOWED_SORT_PROPERTIES);
        return ResponseEntity.ok(
                tenantManagementService.listTenants(appId, managerId, query, validatedPageable));
    }

    @Access(AccessRule.APP_MEMBER)
    @PostMapping
    @Operation(summary = "Create a new tenant under an application")
    public ResponseEntity<TenantResponse> createTenant(
            @PathVariable UUID appId, @Valid @RequestBody CreateTenantRequest request) {
        UUID managerId = appAccessGuard.getCurrentAppManagerPrincipal().appManagerId();
        TenantResponse response = tenantManagementService.createTenant(appId, managerId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @Access(AccessRule.TENANT_ACCESS)
    @GetMapping("/{tenantId}")
    @Operation(summary = "Get tenant details by ID")
    public ResponseEntity<TenantResponse> getTenant(
            @PathVariable UUID appId, @PathVariable UUID tenantId) {
        return ResponseEntity.ok(tenantManagementService.getTenant(appId, tenantId));
    }

    @Access(AccessRule.APP_MEMBER)
    @PatchMapping("/{tenantId}")
    @Operation(summary = "Update tenant name, self-registration, or default role")
    public ResponseEntity<TenantResponse> updateTenant(
            @PathVariable UUID appId,
            @PathVariable UUID tenantId,
            @Valid @RequestBody UpdateTenantRequest request) {
        UUID managerId = appAccessGuard.getCurrentAppManagerPrincipal().appManagerId();
        return ResponseEntity.ok(
                tenantManagementService.updateTenant(appId, managerId, tenantId, request));
    }

    @Access(AccessRule.TENANT_ACCESS)
    @PatchMapping("/{tenantId}/settings")
    @Operation(
            summary = "Update tenant self-registration settings and default role",
            operationId = "updateTenantSettings")
    public ResponseEntity<TenantResponse> updateTenantSettings(
            @PathVariable UUID appId,
            @PathVariable UUID tenantId,
            @Valid @RequestBody UpdateTenantSettingsRequest request) {
        return ResponseEntity.ok(
                tenantManagementService.updateTenantSettings(appId, tenantId, request));
    }

    @Access(AccessRule.APP_MEMBER)
    @PostMapping("/{tenantId}/disable")
    @Operation(summary = "Disable tenant and revoke all tenant refresh tokens")
    public ResponseEntity<Void> disableTenant(
            @PathVariable UUID appId, @PathVariable UUID tenantId) {
        UUID managerId = appAccessGuard.getCurrentAppManagerPrincipal().appManagerId();
        tenantManagementService.disableTenant(appId, managerId, tenantId);
        return ResponseEntity.noContent().build();
    }

    @Access(AccessRule.APP_MEMBER)
    @PostMapping("/{tenantId}/enable")
    @Operation(summary = "Enable an inactive tenant")
    public ResponseEntity<Void> enableTenant(
            @PathVariable UUID appId, @PathVariable UUID tenantId) {
        UUID managerId = appAccessGuard.getCurrentAppManagerPrincipal().appManagerId();
        tenantManagementService.enableTenant(appId, managerId, tenantId);
        return ResponseEntity.noContent().build();
    }

    @Access(AccessRule.APP_MEMBER)
    @DeleteMapping("/{tenantId}")
    @Operation(summary = "Delete an inactive tenant and all its associated data")
    public ResponseEntity<Void> deleteTenant(
            @PathVariable UUID appId, @PathVariable UUID tenantId) {
        UUID managerId = appAccessGuard.getCurrentAppManagerPrincipal().appManagerId();
        tenantManagementService.deleteTenant(appId, managerId, tenantId);
        return ResponseEntity.noContent().build();
    }
}
