package com.company.uaa.controller.management;

import com.company.uaa.dto.tenant.InviteTenantManagerRequest;
import com.company.uaa.dto.tenant.TenantManagerResponse;
import com.company.uaa.service.access.TenantAccessGuardService;
import com.company.uaa.service.tenant.TenantManagerService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/apps/{appId}/tenants/{tenantId}/tenant-managers")
@RequiredArgsConstructor
@Tag(
        name = "Tenant Manager Management",
        description = "Endpoints for assigning, listing, and revoking Tenant Managers")
@SecurityRequirement(name = "bearerAuth")
@PreAuthorize("isAuthenticated()")
public class TenantManagerController {

    private final TenantManagerService tenantManagerService;
    private final TenantAccessGuardService tenantAccessGuard;

    @GetMapping
    @Operation(summary = "List tenant managers for a tenant", operationId = "listTenantManagers")
    public ResponseEntity<List<TenantManagerResponse>> listTenantManagers(
            @PathVariable UUID appId, @PathVariable UUID tenantId) {
        tenantAccessGuard.requireAppManager(appId, tenantId);
        return ResponseEntity.ok(tenantManagerService.listTenantManagers(appId, tenantId));
    }

    @PostMapping
    @Operation(
            summary = "Assign or invite a tenant manager",
            operationId = "assignOrInviteTenantManager")
    public ResponseEntity<TenantManagerResponse> assignOrInviteTenantManager(
            @PathVariable UUID appId,
            @PathVariable UUID tenantId,
            @Valid @RequestBody InviteTenantManagerRequest request) {
        tenantAccessGuard.requireAppManager(appId, tenantId);
        TenantManagerResponse response =
                tenantManagerService.assignOrInviteTenantManager(appId, tenantId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @DeleteMapping("/{userId}")
    @Operation(
            summary = "Revoke tenant manager role from user",
            operationId = "revokeTenantManager")
    public ResponseEntity<Void> revokeTenantManager(
            @PathVariable UUID appId, @PathVariable UUID tenantId, @PathVariable UUID userId) {
        tenantAccessGuard.requireAppManager(appId, tenantId);
        tenantManagerService.revokeTenantManager(appId, tenantId, userId);
        return ResponseEntity.noContent().build();
    }
}
