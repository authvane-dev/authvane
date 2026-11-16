package com.company.uaa.controller;

import com.company.uaa.dto.TenantDto;
import com.company.uaa.service.TenantManagerService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/tenants")
@Tag(name = "Tenant Manager", description = "Tenant, User and Role Administration")
@SecurityRequirement(name = "bearerAuth")
public class TenantManagerController {

    private final TenantManagerService tenantManagerService;

    public TenantManagerController(TenantManagerService tenantManagerService) {
        this.tenantManagerService = tenantManagerService;
    }

    @GetMapping
    @Operation(summary = "List tenants for an application", operationId = "listTenants")
    public ResponseEntity<List<TenantDto>> listTenants(@RequestParam UUID appId) {
        return ResponseEntity.ok(tenantManagerService.listTenants(appId));
    }
}
