package com.company.uaa.controller.management;

import com.company.uaa.config.security.AppManagerPrincipal;
import com.company.uaa.dto.roletemplate.CreateRoleTemplateRequest;
import com.company.uaa.dto.roletemplate.RoleTemplateResponse;
import com.company.uaa.dto.roletemplate.SetPermissionsRequest;
import com.company.uaa.dto.roletemplate.UpdateRoleTemplateRequest;
import com.company.uaa.service.roletemplate.RoleTemplateService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/apps/{appId}/role-templates")
@RequiredArgsConstructor
@Tag(
        name = "Role Templates Management",
        description = "Endpoints for managing application role templates and assigned permissions")
public class RoleTemplateController {

    private final RoleTemplateService roleTemplateService;

    @GetMapping
    @Operation(summary = "List all role templates with permission IDs for an application")
    public ResponseEntity<List<RoleTemplateResponse>> listRoleTemplates(
            @PathVariable UUID appId, @AuthenticationPrincipal AppManagerPrincipal principal) {

        requirePrincipal(principal);
        List<RoleTemplateResponse> templates =
                roleTemplateService.listRoleTemplates(appId, principal.appManagerId());
        return ResponseEntity.ok(templates);
    }

    @GetMapping("/{templateId}")
    @Operation(summary = "Get a single role template by ID")
    public ResponseEntity<RoleTemplateResponse> getRoleTemplate(
            @PathVariable UUID appId,
            @PathVariable UUID templateId,
            @AuthenticationPrincipal AppManagerPrincipal principal) {
        requirePrincipal(principal);
        RoleTemplateResponse template =
                roleTemplateService.getRoleTemplate(appId, principal.appManagerId(), templateId);
        return ResponseEntity.ok(template);
    }

    @PostMapping
    @Operation(summary = "Create a new role template")
    public ResponseEntity<RoleTemplateResponse> createRoleTemplate(
            @PathVariable UUID appId,
            @AuthenticationPrincipal AppManagerPrincipal principal,
            @Valid @RequestBody CreateRoleTemplateRequest request) {
        requirePrincipal(principal);
        RoleTemplateResponse response =
                roleTemplateService.createRoleTemplate(appId, principal.appManagerId(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PatchMapping("/{templateId}")
    @Operation(summary = "Update an existing role template name or description")
    public ResponseEntity<RoleTemplateResponse> updateRoleTemplate(
            @PathVariable UUID appId,
            @PathVariable UUID templateId,
            @AuthenticationPrincipal AppManagerPrincipal principal,
            @Valid @RequestBody UpdateRoleTemplateRequest request) {
        requirePrincipal(principal);
        RoleTemplateResponse response =
                roleTemplateService.updateRoleTemplate(
                        appId, principal.appManagerId(), templateId, request);
        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/{templateId}")
    @Operation(summary = "Delete a role template")
    public ResponseEntity<Void> deleteRoleTemplate(
            @PathVariable UUID appId,
            @PathVariable UUID templateId,
            @AuthenticationPrincipal AppManagerPrincipal principal) {
        requirePrincipal(principal);
        roleTemplateService.deleteRoleTemplate(appId, principal.appManagerId(), templateId);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/{templateId}/permissions")
    @Operation(summary = "Replace all permissions for a role template")
    public ResponseEntity<RoleTemplateResponse> setPermissions(
            @PathVariable UUID appId,
            @PathVariable UUID templateId,
            @AuthenticationPrincipal AppManagerPrincipal principal,
            @Valid @RequestBody SetPermissionsRequest request) {
        requirePrincipal(principal);
        RoleTemplateResponse response =
                roleTemplateService.setPermissions(
                        appId, principal.appManagerId(), templateId, request);
        return ResponseEntity.ok(response);
    }

    private void requirePrincipal(AppManagerPrincipal principal) {
        if (principal == null) {
            throw new com.company.uaa.controller.error.ApiException(
                    com.company.uaa.controller.error.ErrorCode.FORBIDDEN,
                    "Platform AppManager credentials required");
        }
    }
}
