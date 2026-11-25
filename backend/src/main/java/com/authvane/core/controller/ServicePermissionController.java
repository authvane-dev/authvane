package com.authvane.core.controller;

import com.authvane.core.config.security.ServiceClientPrincipal;
import com.authvane.core.dto.PermissionSyncRequest;
import com.authvane.core.dto.PermissionSyncResponse;
import com.authvane.core.dto.RolePermissionsResponse;
import com.authvane.core.service.PermissionSyncService;
import com.authvane.core.service.RolePermissionResolverService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.TreeMap;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.util.DigestUtils;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.context.request.WebRequest;

@RestController
@RequestMapping("/v1/{appSlug}/service")
@RequiredArgsConstructor
@SecurityRequirement(name = "clientBasicAuth")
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
    @ApiResponses({
        @ApiResponse(
                responseCode = "200",
                description = "The catalog now matches the submitted list.",
                content =
                        @Content(
                                mediaType = "application/json",
                                schema = @Schema(implementation = PermissionSyncResponse.class))),
        @ApiResponse(
                responseCode = "400",
                description = "Validation Failed",
                content =
                        @Content(
                                mediaType = "application/problem+json",
                                schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "401",
                description = "Client authentication failed (invalid_client).",
                content =
                        @Content(
                                mediaType = "application/problem+json",
                                schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "404",
                description = "Resource Not Found",
                content =
                        @Content(
                                mediaType = "application/problem+json",
                                schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "409",
                description = "Permission is registered by another client or manual",
                content =
                        @Content(
                                mediaType = "application/problem+json",
                                schema = @Schema(implementation = ProblemDetail.class)))
    })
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
    @Parameter(
            name = "If-None-Match",
            in = ParameterIn.HEADER,
            required = false,
            description =
                    "ETag from a previous response. When it still matches, the server returns 304 without a body.",
            schema = @Schema(type = "string"))
    @ApiResponses({
        @ApiResponse(
                responseCode = "200",
                description = "Permission names for each requested role ID.",
                headers = {
                    @Header(
                            name = "ETag",
                            description =
                                    "Opaque version of the response. Send it back in If-None-Match.",
                            schema = @Schema(type = "string")),
                    @Header(
                            name = "Cache-Control",
                            description = "private, max-age=60",
                            schema = @Schema(type = "string"))
                },
                content =
                        @Content(
                                mediaType = "application/json",
                                schema = @Schema(implementation = RolePermissionsResponse.class))),
        @ApiResponse(
                responseCode = "304",
                description = "The ETag in If-None-Match still matches. The response has no body.",
                content = @Content),
        @ApiResponse(
                responseCode = "401",
                description = "Client authentication failed (invalid_client).",
                content =
                        @Content(
                                mediaType = "application/problem+json",
                                schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
                responseCode = "404",
                description = "Resource Not Found",
                content =
                        @Content(
                                mediaType = "application/problem+json",
                                schema = @Schema(implementation = ProblemDetail.class)))
    })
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
