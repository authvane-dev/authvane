package com.authvane.core.controller;

import com.authvane.core.dto.AppResponse;
import com.authvane.core.dto.AppSummaryResponse;
import com.authvane.core.dto.AppTurnstileRequest;
import com.authvane.core.dto.CreateAppRequest;
import com.authvane.core.dto.PagedResponse;
import com.authvane.core.dto.UpdateAppRequest;
import com.authvane.core.service.AppManagementService;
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
@RequestMapping("/api/v1/apps")
@RequiredArgsConstructor
@Tag(
        name = "App Management",
        description = "Endpoints for managing Apps by authenticated App Managers")
public class AppController {

    private static final Sort APPS_SORT = Sort.by("app.name").ascending();

    private final AppManagementService appManagementService;

    @Access(AccessRule.APP_MANAGER)
    @GetMapping
    @Operation(summary = "List apps for currently authenticated App Manager")
    public ResponseEntity<PagedResponse<AppSummaryResponse>> listApps(
            @PageableDefault(size = 20) Pageable pageable) {
        Pageable validatedPageable = PageRequests.fixedSort(pageable, APPS_SORT);
        return ResponseEntity.ok(appManagementService.listAppsForCurrentManager(validatedPageable));
    }

    @Access(AccessRule.APP_MANAGER)
    @PostMapping
    @Operation(summary = "Create a new app")
    public ResponseEntity<AppResponse> createApp(@Valid @RequestBody CreateAppRequest request) {
        AppResponse response = appManagementService.createApp(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @Access(AccessRule.APP_MEMBER)
    @GetMapping("/{appId}")
    @Operation(summary = "Get app details")
    public ResponseEntity<AppResponse> getApp(@PathVariable UUID appId) {
        return ResponseEntity.ok(appManagementService.getApp(appId));
    }

    @Access(AccessRule.APP_MEMBER)
    @PatchMapping("/{appId}")
    @Operation(summary = "Update app name and description")
    public ResponseEntity<AppResponse> updateApp(
            @PathVariable UUID appId, @Valid @RequestBody UpdateAppRequest request) {
        return ResponseEntity.ok(appManagementService.updateApp(appId, request));
    }

    @Access(AccessRule.APP_PRIMARY_OWNER)
    @PostMapping("/{appId}/disable")
    @Operation(summary = "Disable app (Primary Owner only)")
    public ResponseEntity<Void> disableApp(@PathVariable UUID appId) {
        appManagementService.disableApp(appId);
        return ResponseEntity.noContent().build();
    }

    @Access(AccessRule.APP_PRIMARY_OWNER)
    @PostMapping("/{appId}/enable")
    @Operation(summary = "Enable app (Primary Owner only)")
    public ResponseEntity<Void> enableApp(@PathVariable UUID appId) {
        appManagementService.enableApp(appId);
        return ResponseEntity.noContent().build();
    }

    @Access(AccessRule.APP_MEMBER)
    @PutMapping("/{appId}/turnstile")
    @Operation(summary = "Configure Cloudflare Turnstile keys for an app")
    public ResponseEntity<Void> configureTurnstile(
            @PathVariable UUID appId, @Valid @RequestBody AppTurnstileRequest request) {
        appManagementService.configureTurnstile(appId, request);
        return ResponseEntity.noContent().build();
    }

    @Access(AccessRule.APP_MEMBER)
    @DeleteMapping("/{appId}/turnstile")
    @Operation(summary = "Remove Cloudflare Turnstile keys for an app")
    public ResponseEntity<Void> removeTurnstile(@PathVariable UUID appId) {
        appManagementService.removeTurnstile(appId);
        return ResponseEntity.noContent().build();
    }
}
