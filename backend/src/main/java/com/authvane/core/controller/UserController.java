package com.authvane.core.controller;

import com.authvane.core.dto.InviteUserRequest;
import com.authvane.core.dto.PagedResponse;
import com.authvane.core.dto.UpdateUserRequest;
import com.authvane.core.dto.UserDetailResponse;
import com.authvane.core.dto.UserListItem;
import com.authvane.core.service.TenantAccessGuardService;
import com.authvane.core.service.TenantAccessLevel;
import com.authvane.core.service.UserManagementService;
import com.authvane.core.service.UserRoleService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/apps/{appId}/tenants/{tenantId}/users")
@RequiredArgsConstructor
@Tag(
        name = "User Management",
        description = "Endpoints for managing tenant users and role assignments")
public class UserController {

    private static final Set<String> ALLOWED_SORT_PROPERTIES =
            Set.of("email", "firstName", "lastName", "status", "createdAt");

    private final TenantAccessGuardService tenantAccessGuard;
    private final UserManagementService userManagementService;
    private final UserRoleService userRoleService;

    @Access(AccessRule.TENANT_ACCESS)
    @GetMapping
    @Operation(summary = "List tenant users with optional search and roles")
    public ResponseEntity<PagedResponse<UserListItem>> listUsers(
            @PathVariable UUID appId,
            @PathVariable UUID tenantId,
            @RequestParam(required = false) String query,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC)
                    Pageable pageable) {
        Pageable validatedPageable = PageRequests.allowedSort(pageable, ALLOWED_SORT_PROPERTIES);
        PagedResponse<UserListItem> response =
                userManagementService.listUsers(appId, tenantId, query, validatedPageable);
        return ResponseEntity.ok(response);
    }

    @Access(AccessRule.TENANT_ACCESS)
    @GetMapping("/{userId}")
    @Operation(summary = "Get user details with roles")
    public ResponseEntity<UserDetailResponse> getUser(
            @PathVariable UUID appId, @PathVariable UUID tenantId, @PathVariable UUID userId) {
        UserDetailResponse response = userManagementService.getUser(appId, tenantId, userId);
        return ResponseEntity.ok(response);
    }

    @Access(AccessRule.TENANT_ACCESS)
    @PostMapping
    @Operation(summary = "Invite a new user to the tenant")
    public ResponseEntity<UserDetailResponse> inviteUser(
            @PathVariable UUID appId,
            @PathVariable UUID tenantId,
            @Valid @RequestBody InviteUserRequest request) {
        UserDetailResponse response = userManagementService.inviteUser(appId, tenantId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @Access(AccessRule.TENANT_ACCESS)
    @PatchMapping("/{userId}")
    @Operation(summary = "Update user details (firstName, lastName, metadata)")
    public ResponseEntity<UserDetailResponse> updateUser(
            @PathVariable UUID appId,
            @PathVariable UUID tenantId,
            @PathVariable UUID userId,
            @Valid @RequestBody UpdateUserRequest request) {
        UserDetailResponse response =
                userManagementService.updateUser(appId, tenantId, userId, request);
        return ResponseEntity.ok(response);
    }

    @Access(AccessRule.TENANT_ACCESS)
    @PostMapping("/{userId}/resend-invitation")
    @Operation(summary = "Resend invitation email to user")
    public ResponseEntity<Void> resendInvitation(
            @PathVariable UUID appId, @PathVariable UUID tenantId, @PathVariable UUID userId) {
        userManagementService.resendInvitation(appId, tenantId, userId);
        return ResponseEntity.noContent().build();
    }

    @Access(AccessRule.TENANT_ACCESS)
    @PostMapping("/{userId}/disable")
    @Operation(summary = "Disable user and revoke active refresh tokens")
    public ResponseEntity<Void> disableUser(
            @PathVariable UUID appId, @PathVariable UUID tenantId, @PathVariable UUID userId) {
        TenantAccessLevel accessLevel = tenantAccessGuard.require(appId, tenantId);
        userManagementService.disableUser(appId, tenantId, userId, accessLevel);
        return ResponseEntity.noContent().build();
    }

    @Access(AccessRule.TENANT_ACCESS)
    @PostMapping("/{userId}/enable")
    @Operation(summary = "Enable user")
    public ResponseEntity<Void> enableUser(
            @PathVariable UUID appId, @PathVariable UUID tenantId, @PathVariable UUID userId) {
        TenantAccessLevel accessLevel = tenantAccessGuard.require(appId, tenantId);
        userManagementService.enableUser(appId, tenantId, userId, accessLevel);
        return ResponseEntity.noContent().build();
    }

    @Access(AccessRule.TENANT_ACCESS)
    @PostMapping("/{userId}/unlock")
    @Operation(summary = "Unlock user password sign-in")
    public ResponseEntity<Void> unlockUser(
            @PathVariable UUID appId, @PathVariable UUID tenantId, @PathVariable UUID userId) {
        TenantAccessLevel accessLevel = tenantAccessGuard.require(appId, tenantId);
        userManagementService.unlockUser(appId, tenantId, userId, accessLevel);
        return ResponseEntity.noContent().build();
    }

    @Access(AccessRule.TENANT_ACCESS)
    @PostMapping("/{userId}/mfa/reset")
    @Operation(summary = "Reset user two-step verification")
    public ResponseEntity<Void> resetUserMfa(
            @PathVariable UUID appId, @PathVariable UUID tenantId, @PathVariable UUID userId) {
        TenantAccessLevel accessLevel = tenantAccessGuard.require(appId, tenantId);
        userManagementService.resetUserMfa(appId, tenantId, userId, accessLevel);
        return ResponseEntity.noContent().build();
    }

    @Access(AccessRule.TENANT_ACCESS)
    @DeleteMapping("/{userId}")
    @Operation(summary = "Delete user and associated tokens/roles")
    public ResponseEntity<Void> deleteUser(
            @PathVariable UUID appId, @PathVariable UUID tenantId, @PathVariable UUID userId) {
        TenantAccessLevel accessLevel = tenantAccessGuard.require(appId, tenantId);
        userManagementService.deleteUser(appId, tenantId, userId, accessLevel);
        return ResponseEntity.noContent().build();
    }

    @Access(AccessRule.TENANT_ACCESS)
    @PostMapping("/{userId}/roles/{roleId}")
    @Operation(summary = "Assign a role to a user")
    public ResponseEntity<Void> assignRole(
            @PathVariable UUID appId,
            @PathVariable UUID tenantId,
            @PathVariable UUID userId,
            @PathVariable UUID roleId) {
        userRoleService.assignRole(appId, tenantId, userId, roleId);
        return ResponseEntity.noContent().build();
    }

    @Access(AccessRule.TENANT_ACCESS)
    @DeleteMapping("/{userId}/roles/{roleId}")
    @Operation(summary = "Revoke a role from a user")
    public ResponseEntity<Void> revokeRole(
            @PathVariable UUID appId,
            @PathVariable UUID tenantId,
            @PathVariable UUID userId,
            @PathVariable UUID roleId) {
        userRoleService.revokeRole(appId, tenantId, userId, roleId);
        return ResponseEntity.noContent().build();
    }
}
