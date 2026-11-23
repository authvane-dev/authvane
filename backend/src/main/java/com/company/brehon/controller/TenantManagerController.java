package com.company.brehon.controller;

import com.company.brehon.dto.InviteTenantManagerRequest;
import com.company.brehon.dto.PagedResponse;
import com.company.brehon.dto.TenantManagerResponse;
import com.company.brehon.service.TenantManagerService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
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

    private static final Sort TENANT_MANAGERS_SORT = Sort.by("createdAt").descending();

    private final TenantManagerService tenantManagerService;

    @Access(AccessRule.TENANT_APP_MANAGER)
    @GetMapping
    @Operation(summary = "List tenant managers for a tenant", operationId = "listTenantManagers")
    public ResponseEntity<PagedResponse<TenantManagerResponse>> listTenantManagers(
            @PathVariable UUID appId,
            @PathVariable UUID tenantId,
            @PageableDefault(size = 20) Pageable pageable) {
        Pageable validatedPageable = PageRequests.fixedSort(pageable, TENANT_MANAGERS_SORT);
        return ResponseEntity.ok(
                tenantManagerService.listTenantManagers(appId, tenantId, validatedPageable));
    }

    @Access(AccessRule.TENANT_APP_MANAGER)
    @PostMapping
    @Operation(
            summary = "Assign or invite a tenant manager",
            operationId = "assignOrInviteTenantManager")
    public ResponseEntity<TenantManagerResponse> assignOrInviteTenantManager(
            @PathVariable UUID appId,
            @PathVariable UUID tenantId,
            @Valid @RequestBody InviteTenantManagerRequest request) {
        TenantManagerResponse response =
                tenantManagerService.assignOrInviteTenantManager(appId, tenantId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @Access(AccessRule.TENANT_APP_MANAGER)
    @DeleteMapping("/{userId}")
    @Operation(
            summary = "Revoke tenant manager role from user",
            operationId = "revokeTenantManager")
    public ResponseEntity<Void> revokeTenantManager(
            @PathVariable UUID appId, @PathVariable UUID tenantId, @PathVariable UUID userId) {
        tenantManagerService.revokeTenantManager(appId, tenantId, userId);
        return ResponseEntity.noContent().build();
    }
}
