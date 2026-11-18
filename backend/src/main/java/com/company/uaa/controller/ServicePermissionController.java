package com.company.uaa.controller.service;

import com.company.uaa.config.security.ServiceClientPrincipal;
import com.company.uaa.dto.service.PermissionSyncRequest;
import com.company.uaa.dto.service.PermissionSyncResponse;
import com.company.uaa.dto.service.RolePermissionsResponse;
import com.company.uaa.service.permission.PermissionSyncService;
import com.company.uaa.service.permission.RolePermissionResolverService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/{appSlug}/service")
@RequiredArgsConstructor
@Tag(
        name = "Service Integration",
        description =
                "Service-to-service endpoints for permission synchronization and role-permission resolution")
public class ServicePermissionController {

    private final PermissionSyncService permissionSyncService;
    private final RolePermissionResolverService rolePermissionResolver;

    @PutMapping("/permissions")
    @Operation(summary = "Sync service permissions into the application catalog")
    public ResponseEntity<PermissionSyncResponse> syncPermissions(
            @PathVariable String appSlug,
            @AuthenticationPrincipal ServiceClientPrincipal principal,
            @Valid @RequestBody PermissionSyncRequest request) {

        PermissionSyncResponse response =
                permissionSyncService.syncPermissions(
                        principal.appId(), principal.clientId(), request);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/role-permissions")
    @Operation(summary = "Resolve active permission names for the given role IDs")
    public ResponseEntity<RolePermissionsResponse> getRolePermissions(
            @PathVariable String appSlug,
            @AuthenticationPrincipal ServiceClientPrincipal principal,
            @RequestParam("roleIds") List<UUID> roleIds) {

        RolePermissionsResponse response =
                rolePermissionResolver.resolve(principal.appId(), roleIds);
        return ResponseEntity.ok(response);
    }
}
