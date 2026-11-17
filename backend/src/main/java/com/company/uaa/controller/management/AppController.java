package com.company.uaa.controller.management;

import com.company.uaa.dto.app.AppResponse;
import com.company.uaa.dto.app.AppSummaryResponse;
import com.company.uaa.dto.app.CreateAppRequest;
import com.company.uaa.dto.app.UpdateAppRequest;
import com.company.uaa.service.access.AppAccessGuardService;
import com.company.uaa.service.app.AppManagementService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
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

    private final AppManagementService appManagementService;
    private final AppAccessGuardService appAccessGuard;

    @GetMapping
    @Operation(summary = "List apps for currently authenticated App Manager")
    public ResponseEntity<List<AppSummaryResponse>> listApps() {
        appAccessGuard.getCurrentAppManagerPrincipal();
        return ResponseEntity.ok(appManagementService.listAppsForCurrentManager());
    }

    @PostMapping
    @Operation(summary = "Create a new app")
    public ResponseEntity<AppResponse> createApp(@Valid @RequestBody CreateAppRequest request) {
        appAccessGuard.getCurrentAppManagerPrincipal();
        AppResponse response = appManagementService.createApp(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/{appId}")
    @Operation(summary = "Get app details")
    public ResponseEntity<AppResponse> getApp(@PathVariable UUID appId) {
        appAccessGuard.requireMember(appId);
        return ResponseEntity.ok(appManagementService.getApp(appId));
    }

    @PatchMapping("/{appId}")
    @Operation(summary = "Update app name and description")
    public ResponseEntity<AppResponse> updateApp(
            @PathVariable UUID appId, @Valid @RequestBody UpdateAppRequest request) {
        appAccessGuard.requireMember(appId);
        return ResponseEntity.ok(appManagementService.updateApp(appId, request));
    }

    @PostMapping("/{appId}/disable")
    @Operation(summary = "Disable app (Primary Owner only)")
    public ResponseEntity<Void> disableApp(@PathVariable UUID appId) {
        appAccessGuard.requirePrimaryOwner(appId);
        appManagementService.disableApp(appId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{appId}/enable")
    @Operation(summary = "Enable app (Primary Owner only)")
    public ResponseEntity<Void> enableApp(@PathVariable UUID appId) {
        appAccessGuard.requirePrimaryOwner(appId);
        appManagementService.enableApp(appId);
        return ResponseEntity.noContent().build();
    }
}
