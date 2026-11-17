package com.company.uaa.controller.management;

import com.company.uaa.dto.role.CreateRoleRequest;
import com.company.uaa.dto.role.RoleResponse;
import com.company.uaa.dto.role.UpdateRoleRequest;
import com.company.uaa.service.access.TenantAccessGuardService;
import com.company.uaa.service.role.RoleManagementService;
import com.company.uaa.service.role.RolePermissionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/apps/{appId}/tenants/{tenantId}/roles")
@RequiredArgsConstructor
@Tag(name = "Role Management", description = "Endpoints for managing tenant roles and permissions")
public class RoleController {

    private final TenantAccessGuardService tenantAccessGuard;
    private final RoleManagementService roleManagementService;
    private final RolePermissionService rolePermissionService;

    @GetMapping
    @Operation(summary = "List tenant roles with permission and user counts")
    public ResponseEntity<List<RoleResponse>> listRoles(
            @PathVariable UUID appId,
            @PathVariable UUID tenantId) {
        tenantAccessGuard.require(appId, tenantId);
        List<RoleResponse> roles = roleManagementService.listRoles(appId, tenantId);
        return ResponseEntity.ok(roles);
    }

    @GetMapping("/{roleId}")
    @Operation(summary = "Get role details with assigned permissions")
    public ResponseEntity<RoleResponse> getRole(
            @PathVariable UUID appId,
            @PathVariable UUID tenantId,
            @PathVariable UUID roleId) {
        tenantAccessGuard.require(appId, tenantId);
        RoleResponse role = roleManagementService.getRole(appId, tenantId, roleId);
        return ResponseEntity.ok(role);
    }

    @PostMapping
    @Operation(summary = "Create a custom role for the tenant")
    public ResponseEntity<RoleResponse> createRole(
            @PathVariable UUID appId,
            @PathVariable UUID tenantId,
            @Valid @RequestBody CreateRoleRequest request) {
        tenantAccessGuard.require(appId, tenantId);
        RoleResponse role = roleManagementService.createRole(appId, tenantId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(role);
    }

    @PatchMapping("/{roleId}")
    @Operation(summary = "Update a role (name and/or description)")
    public ResponseEntity<RoleResponse> updateRole(
            @PathVariable UUID appId,
            @PathVariable UUID tenantId,
            @PathVariable UUID roleId,
            @Valid @RequestBody UpdateRoleRequest request) {
        tenantAccessGuard.require(appId, tenantId);
        RoleResponse role = roleManagementService.updateRole(appId, tenantId, roleId, request);
        return ResponseEntity.ok(role);
    }

    @DeleteMapping("/{roleId}")
    @Operation(summary = "Delete a custom role")
    public ResponseEntity<Void> deleteRole(
            @PathVariable UUID appId,
            @PathVariable UUID tenantId,
            @PathVariable UUID roleId) {
        tenantAccessGuard.require(appId, tenantId);
        roleManagementService.deleteRole(appId, tenantId, roleId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{roleId}/permissions/{permissionId}")
    @Operation(summary = "Assign a permission from catalog to role")
    public ResponseEntity<Void> assignPermission(
            @PathVariable UUID appId,
            @PathVariable UUID tenantId,
            @PathVariable UUID roleId,
            @PathVariable UUID permissionId) {
        tenantAccessGuard.require(appId, tenantId);
        rolePermissionService.assignPermission(appId, tenantId, roleId, permissionId);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{roleId}/permissions/{permissionId}")
    @Operation(summary = "Revoke a permission from role")
    public ResponseEntity<Void> revokePermission(
            @PathVariable UUID appId,
            @PathVariable UUID tenantId,
            @PathVariable UUID roleId,
            @PathVariable UUID permissionId) {
        tenantAccessGuard.require(appId, tenantId);
        rolePermissionService.revokePermission(appId, tenantId, roleId, permissionId);
        return ResponseEntity.noContent().build();
    }
}
