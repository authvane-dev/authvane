package com.company.brehon.controller;

import com.company.brehon.dto.CreateRoleTemplateRequest;
import com.company.brehon.dto.PagedResponse;
import com.company.brehon.dto.RoleTemplateResponse;
import com.company.brehon.dto.SetPermissionsRequest;
import com.company.brehon.dto.UpdateRoleTemplateRequest;
import com.company.brehon.service.AppAccessGuardService;
import com.company.brehon.service.RoleTemplateService;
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
@RequestMapping("/api/v1/apps/{appId}/role-templates")
@RequiredArgsConstructor
@Tag(
        name = "Role Templates Management",
        description = "Endpoints for managing application role templates and assigned permissions")
public class RoleTemplateController {

    private static final Sort ROLE_TEMPLATES_SORT = Sort.by("name").ascending();

    private final RoleTemplateService roleTemplateService;
    private final AppAccessGuardService appAccessGuard;

    @Access(AccessRule.APP_MEMBER)
    @GetMapping
    @Operation(summary = "List all role templates with permission IDs for an application")
    public ResponseEntity<PagedResponse<RoleTemplateResponse>> listRoleTemplates(
            @PathVariable UUID appId, @PageableDefault(size = 20) Pageable pageable) {
        UUID managerId = appAccessGuard.getCurrentAppManagerPrincipal().appManagerId();
        Pageable validatedPageable = PageRequests.fixedSort(pageable, ROLE_TEMPLATES_SORT);
        PagedResponse<RoleTemplateResponse> templates =
                roleTemplateService.listRoleTemplates(appId, managerId, validatedPageable);
        return ResponseEntity.ok(templates);
    }

    @Access(AccessRule.APP_MEMBER)
    @GetMapping("/{templateId}")
    @Operation(summary = "Get a single role template by ID")
    public ResponseEntity<RoleTemplateResponse> getRoleTemplate(
            @PathVariable UUID appId, @PathVariable UUID templateId) {
        UUID managerId = appAccessGuard.getCurrentAppManagerPrincipal().appManagerId();
        RoleTemplateResponse template =
                roleTemplateService.getRoleTemplate(appId, managerId, templateId);
        return ResponseEntity.ok(template);
    }

    @Access(AccessRule.APP_MEMBER)
    @PostMapping
    @Operation(summary = "Create a new role template")
    public ResponseEntity<RoleTemplateResponse> createRoleTemplate(
            @PathVariable UUID appId, @Valid @RequestBody CreateRoleTemplateRequest request) {
        UUID managerId = appAccessGuard.getCurrentAppManagerPrincipal().appManagerId();
        RoleTemplateResponse response =
                roleTemplateService.createRoleTemplate(appId, managerId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @Access(AccessRule.APP_MEMBER)
    @PatchMapping("/{templateId}")
    @Operation(summary = "Update an existing role template name or description")
    public ResponseEntity<RoleTemplateResponse> updateRoleTemplate(
            @PathVariable UUID appId,
            @PathVariable UUID templateId,
            @Valid @RequestBody UpdateRoleTemplateRequest request) {
        UUID managerId = appAccessGuard.getCurrentAppManagerPrincipal().appManagerId();
        RoleTemplateResponse response =
                roleTemplateService.updateRoleTemplate(appId, managerId, templateId, request);
        return ResponseEntity.ok(response);
    }

    @Access(AccessRule.APP_MEMBER)
    @DeleteMapping("/{templateId}")
    @Operation(summary = "Delete a role template")
    public ResponseEntity<Void> deleteRoleTemplate(
            @PathVariable UUID appId, @PathVariable UUID templateId) {
        UUID managerId = appAccessGuard.getCurrentAppManagerPrincipal().appManagerId();
        roleTemplateService.deleteRoleTemplate(appId, managerId, templateId);
        return ResponseEntity.noContent().build();
    }

    @Access(AccessRule.APP_MEMBER)
    @PutMapping("/{templateId}/permissions")
    @Operation(summary = "Replace all permissions for a role template")
    public ResponseEntity<RoleTemplateResponse> setPermissions(
            @PathVariable UUID appId,
            @PathVariable UUID templateId,
            @Valid @RequestBody SetPermissionsRequest request) {
        UUID managerId = appAccessGuard.getCurrentAppManagerPrincipal().appManagerId();
        RoleTemplateResponse response =
                roleTemplateService.setPermissions(appId, managerId, templateId, request);
        return ResponseEntity.ok(response);
    }
}
