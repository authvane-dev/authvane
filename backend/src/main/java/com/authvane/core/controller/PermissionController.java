package com.authvane.core.controller;

import com.authvane.core.config.security.AppManagerPrincipal;
import com.authvane.core.dto.CreatePermissionRequest;
import com.authvane.core.dto.PagedResponse;
import com.authvane.core.dto.PermissionResponse;
import com.authvane.core.dto.UpdatePermissionRequest;
import com.authvane.core.model.PermissionSource;
import com.authvane.core.model.PermissionStatus;
import com.authvane.core.service.AppAccessGuardService;
import com.authvane.core.service.PermissionManagementService;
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

    private static final Sort PERMISSIONS_SORT =
            Sort.by("groupName").ascending().and(Sort.by("name").ascending());

    private final PermissionManagementService permissionManagementService;
    private final AppAccessGuardService appAccessGuard;

    @Access(AccessRule.APP_MEMBER_OR_TENANT_MANAGER)
    @GetMapping
    @Operation(summary = "List application permission catalog with optional filtering")
    public ResponseEntity<PagedResponse<PermissionResponse>> listPermissions(
            @PathVariable UUID appId,
            @RequestParam(required = false) String group,
            @RequestParam(required = false) PermissionStatus status,
            @RequestParam(required = false) PermissionSource source,
            @PageableDefault(size = 20) Pageable pageable) {
        Pageable validatedPageable = PageRequests.fixedSort(pageable, PERMISSIONS_SORT);
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof AppManagerPrincipal amp) {
            return ResponseEntity.ok(
                    permissionManagementService.listPermissions(
                            appId, amp.appManagerId(), group, status, source, validatedPageable));
        }
        return ResponseEntity.ok(
                permissionManagementService.listActivePermissions(appId, validatedPageable));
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
