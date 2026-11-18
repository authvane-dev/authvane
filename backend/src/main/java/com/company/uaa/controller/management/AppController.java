package com.company.uaa.controller.management;

import com.company.uaa.controller.access.Access;
import com.company.uaa.controller.access.AccessRule;
import com.company.uaa.dto.app.AppResponse;
import com.company.uaa.dto.app.AppSummaryResponse;
import com.company.uaa.dto.app.CreateAppRequest;
import com.company.uaa.dto.app.UpdateAppRequest;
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

    @Access(AccessRule.APP_MANAGER)
    @GetMapping
    @Operation(summary = "List apps for currently authenticated App Manager")
    public ResponseEntity<List<AppSummaryResponse>> listApps() {
        return ResponseEntity.ok(appManagementService.listAppsForCurrentManager());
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
}
