package com.company.uaa.controller.management;

import com.company.uaa.config.security.AppManagerPrincipal;
import com.company.uaa.config.security.AppUserPrincipal;
import com.company.uaa.controller.error.ApiException;
import com.company.uaa.controller.error.ErrorCode;
import com.company.uaa.dto.permission.CreatePermissionRequest;
import com.company.uaa.dto.permission.PermissionResponse;
import com.company.uaa.dto.permission.UpdatePermissionRequest;
import com.company.uaa.model.enums.PermissionSource;
import com.company.uaa.model.enums.PermissionStatus;
import com.company.uaa.repository.UserRoleRepository;
import com.company.uaa.service.permission.PermissionManagementService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/apps/{appId}/permissions")
@RequiredArgsConstructor
@Tag(name = "Permission Catalog Management", description = "Endpoints for viewing and managing application permissions")
public class PermissionController {

    private final PermissionManagementService permissionManagementService;
    private final UserRoleRepository userRoleRepository;

    @GetMapping
    @Operation(summary = "List application permission catalog with optional filtering")
    public ResponseEntity<List<PermissionResponse>> listPermissions(
            @PathVariable UUID appId,
            Authentication authentication,
            @RequestParam(required = false) String group,
            @RequestParam(required = false) PermissionStatus status,
            @RequestParam(required = false) PermissionSource source) {

        if (authentication == null || !authentication.isAuthenticated()) {
            throw new ApiException(ErrorCode.UNAUTHORIZED, "Authentication required");
        }

        Object principal = authentication.getPrincipal();
        if (principal instanceof AppManagerPrincipal amp) {
            List<PermissionResponse> permissions = permissionManagementService.listPermissions(
                    appId,
                    amp.appManagerId(),
                    group,
                    status,
                    source
            );
            return ResponseEntity.ok(permissions);
        } else if (principal instanceof AppUserPrincipal aup) {
            if (!aup.appId().equals(appId)) {
                throw new ApiException(ErrorCode.FORBIDDEN, "Application scope mismatch");
            }
            boolean isTenantManager = userRoleRepository.findByUserIdAndTenantIdAndRoleName(
                    aup.userId(), aup.tenantId(), "TENANT_MANAGER").isPresent();
            if (!isTenantManager) {
                throw new ApiException(ErrorCode.FORBIDDEN, "Tenant Manager role required to access permission catalog");
            }
            return ResponseEntity.ok(permissionManagementService.listActivePermissions(appId));
        }

        throw new ApiException(ErrorCode.FORBIDDEN, "Access forbidden");
    }

    @PostMapping
    @Operation(summary = "Create a manual permission in the application catalog")
    public ResponseEntity<PermissionResponse> createPermission(
            @PathVariable UUID appId,
            @AuthenticationPrincipal AppManagerPrincipal principal,
            @Valid @RequestBody CreatePermissionRequest request) {
        requirePrincipal(principal);
        PermissionResponse response = permissionManagementService.createPermission(
                appId,
                principal.appManagerId(),
                request
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PatchMapping("/{permissionId}")
    @Operation(summary = "Update a manual permission (group name and/or description)")
    public ResponseEntity<PermissionResponse> updatePermission(
            @PathVariable UUID appId,
            @PathVariable UUID permissionId,
            @AuthenticationPrincipal AppManagerPrincipal principal,
            @Valid @RequestBody UpdatePermissionRequest request) {
        requirePrincipal(principal);
        PermissionResponse response = permissionManagementService.updatePermission(
                appId,
                principal.appManagerId(),
                permissionId,
                request
        );
        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/{permissionId}")
    @Operation(summary = "Delete an unused manual permission")
    public ResponseEntity<Void> deletePermission(
            @PathVariable UUID appId,
            @PathVariable UUID permissionId,
            @AuthenticationPrincipal AppManagerPrincipal principal) {
        requirePrincipal(principal);
        permissionManagementService.deletePermission(appId, principal.appManagerId(), permissionId);
        return ResponseEntity.noContent().build();
    }

    private void requirePrincipal(AppManagerPrincipal principal) {
        if (principal == null) {
            throw new ApiException(
                    ErrorCode.FORBIDDEN,
                    "Platform AppManager credentials required"
            );
        }
    }
}
