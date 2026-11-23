package com.company.brehon.controller;

import com.company.brehon.dto.CreateRoleRequest;
import com.company.brehon.dto.PagedResponse;
import com.company.brehon.dto.RoleResponse;
import com.company.brehon.dto.UpdateRoleRequest;
import com.company.brehon.service.RoleManagementService;
import com.company.brehon.service.RolePermissionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/apps/{appId}/tenants/{tenantId}/roles")
@RequiredArgsConstructor
@Tag(name = "Role Management", description = "Endpoints for managing tenant roles and permissions")
public class RoleController {

    private static final Sort ROLES_SORT = Sort.by("name").ascending();

    private final RoleManagementService roleManagementService;
    private final RolePermissionService rolePermissionService;

    @Access(AccessRule.TENANT_ACCESS)
    @GetMapping
    @Operation(summary = "List tenant roles with permission and user counts")
    public ResponseEntity<PagedResponse<RoleResponse>> listRoles(
            @PathVariable UUID appId,
            @PathVariable UUID tenantId,
            @PageableDefault(size = 20) Pageable pageable) {
        Pageable validatedPageable = PageRequests.fixedSort(pageable, ROLES_SORT);
        PagedResponse<RoleResponse> roles =
                roleManagementService.listRoles(appId, tenantId, validatedPageable);
        return ResponseEntity.ok(roles);
    }

    @Access(AccessRule.TENANT_ACCESS)
    @GetMapping("/{roleId}")
    @Operation(summary = "Get role details with assigned permissions")
    public ResponseEntity<RoleResponse> getRole(
            @PathVariable UUID appId, @PathVariable UUID tenantId, @PathVariable UUID roleId) {
        RoleResponse role = roleManagementService.getRole(appId, tenantId, roleId);
        return ResponseEntity.ok(role);
    }

    @Access(AccessRule.TENANT_ACCESS)
    @PostMapping
    @Operation(summary = "Create a custom role for the tenant")
    public ResponseEntity<RoleResponse> createRole(
            @PathVariable UUID appId,
            @PathVariable UUID tenantId,
            @Valid @RequestBody CreateRoleRequest request) {
        RoleResponse role = roleManagementService.createRole(appId, tenantId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(role);
    }

    @Access(AccessRule.TENANT_ACCESS)
    @PatchMapping("/{roleId}")
    @Operation(summary = "Update a role (name and/or description)")
    public ResponseEntity<RoleResponse> updateRole(
            @PathVariable UUID appId,
            @PathVariable UUID tenantId,
            @PathVariable UUID roleId,
            @Valid @RequestBody UpdateRoleRequest request) {
        RoleResponse role = roleManagementService.updateRole(appId, tenantId, roleId, request);
        return ResponseEntity.ok(role);
    }

    @Access(AccessRule.TENANT_ACCESS)
    @DeleteMapping("/{roleId}")
    @Operation(summary = "Delete a custom role")
    public ResponseEntity<Void> deleteRole(
            @PathVariable UUID appId, @PathVariable UUID tenantId, @PathVariable UUID roleId) {
        roleManagementService.deleteRole(appId, tenantId, roleId);
        return ResponseEntity.noContent().build();
    }

    @Access(AccessRule.TENANT_ACCESS)
    @PostMapping("/{roleId}/permissions/{permissionId}")
    @Operation(summary = "Assign a permission from catalog to role")
    public ResponseEntity<Void> assignPermission(
            @PathVariable UUID appId,
            @PathVariable UUID tenantId,
            @PathVariable UUID roleId,
            @PathVariable UUID permissionId) {
        rolePermissionService.assignPermission(appId, tenantId, roleId, permissionId);
        return ResponseEntity.noContent().build();
    }

    @Access(AccessRule.TENANT_ACCESS)
    @DeleteMapping("/{roleId}/permissions/{permissionId}")
    @Operation(summary = "Revoke a permission from role")
    public ResponseEntity<Void> revokePermission(
            @PathVariable UUID appId,
            @PathVariable UUID tenantId,
            @PathVariable UUID roleId,
            @PathVariable UUID permissionId) {
        rolePermissionService.revokePermission(appId, tenantId, roleId, permissionId);
        return ResponseEntity.noContent().build();
    }
}
