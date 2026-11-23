package com.company.brehon.controller;

import com.company.brehon.config.security.ServiceClientPrincipal;
import com.company.brehon.dto.PermissionSyncRequest;
import com.company.brehon.dto.PermissionSyncResponse;
import com.company.brehon.dto.RolePermissionsResponse;
import com.company.brehon.service.PermissionSyncService;
import com.company.brehon.service.RolePermissionResolverService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.TreeMap;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.util.DigestUtils;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.context.request.WebRequest;

@RestController
@RequestMapping("/v1/{appSlug}/service")
@RequiredArgsConstructor
@Tag(
        name = "Service Integration",
        description =
                "Service-to-service endpoints for permission synchronization and role-permission resolution")
public class ServicePermissionController {

    private static final Duration ROLE_PERMISSIONS_MAX_AGE = Duration.ofSeconds(60);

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
            @RequestParam("roleIds") List<UUID> roleIds,
            WebRequest webRequest) {

        RolePermissionsResponse response =
                rolePermissionResolver.resolve(principal.appId(), roleIds);
        String etag = rolePermissionsEtag(response);
        if (webRequest.checkNotModified(etag)) {
            return null;
        }
        return ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(ROLE_PERMISSIONS_MAX_AGE).cachePrivate())
                .eTag(etag)
                .body(response);
    }

    private static String rolePermissionsEtag(RolePermissionsResponse response) {
        StringBuilder canonical = new StringBuilder();
        new TreeMap<>(response.getRoles())
                .forEach(
                        (roleId, permissions) -> {
                            canonical.append(roleId).append('=');
                            canonical.append(
                                    String.join(",", permissions.stream().sorted().toList()));
                            canonical.append(';');
                        });
        return DigestUtils.md5DigestAsHex(canonical.toString().getBytes(StandardCharsets.UTF_8));
    }
}
