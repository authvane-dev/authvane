package com.company.uaa.controller.management;

import com.company.uaa.config.security.AppManagerPrincipal;
import com.company.uaa.controller.access.Access;
import com.company.uaa.controller.access.AccessRule;
import com.company.uaa.dto.permission.CreatePermissionRequest;
import com.company.uaa.dto.permission.PermissionResponse;
import com.company.uaa.dto.permission.UpdatePermissionRequest;
import com.company.uaa.model.enums.PermissionSource;
import com.company.uaa.model.enums.PermissionStatus;
import com.company.uaa.service.access.AppAccessGuardService;
import com.company.uaa.service.permission.PermissionManagementService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/apps/{appId}/permissions")
@RequiredArgsConstructor
@Tag(
        name = "Permission Catalog Management",
        description = "Endpoints for viewing and managing application permissions")
public class PermissionController {

    private final PermissionManagementService permissionManagementService;
    private final AppAccessGuardService appAccessGuard;

    @Access(AccessRule.APP_MEMBER_OR_TENANT_MANAGER)
    @GetMapping
    @Operation(summary = "List application permission catalog with optional filtering")
    public ResponseEntity<List<PermissionResponse>> listPermissions(
            @PathVariable UUID appId,
            @RequestParam(required = false) String group,
            @RequestParam(required = false) PermissionStatus status,
            @RequestParam(required = false) PermissionSource source) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof AppManagerPrincipal amp) {
            return ResponseEntity.ok(
                    permissionManagementService.listPermissions(
                            appId, amp.appManagerId(), group, status, source));
        }
        return ResponseEntity.ok(permissionManagementService.listActivePermissions(appId));
    }

    @Access(AccessRule.APP_MEMBER)
    @PostMapping
    @Operation(summary = "Create a manual permission in the application catalog")
    public ResponseEntity<PermissionResponse> createPermission(
            @PathVariable UUID appId, @Valid @RequestBody CreatePermissionRequest request) {
        UUID managerId = appAccessGuard.getCurrentAppManagerPrincipal().appManagerId();
        PermissionResponse response =
                permissionManagementService.createPermission(appId, managerId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @Access(AccessRule.APP_MEMBER)
    @PatchMapping("/{permissionId}")
    @Operation(summary = "Update a manual permission (group name and/or description)")
    public ResponseEntity<PermissionResponse> updatePermission(
            @PathVariable UUID appId,
            @PathVariable UUID permissionId,
            @Valid @RequestBody UpdatePermissionRequest request) {
        UUID managerId = appAccessGuard.getCurrentAppManagerPrincipal().appManagerId();
        PermissionResponse response =
                permissionManagementService.updatePermission(
                        appId, managerId, permissionId, request);
        return ResponseEntity.ok(response);
    }

    @Access(AccessRule.APP_MEMBER)
    @DeleteMapping("/{permissionId}")
    @Operation(summary = "Delete an unused manual permission")
    public ResponseEntity<Void> deletePermission(
            @PathVariable UUID appId, @PathVariable UUID permissionId) {
        UUID managerId = appAccessGuard.getCurrentAppManagerPrincipal().appManagerId();
        permissionManagementService.deletePermission(appId, managerId, permissionId);
        return ResponseEntity.noContent().build();
    }
}
