package com.company.uaa.controller;

import com.company.uaa.dto.AppDto;
import com.company.uaa.dto.CreateAppRequest;
import com.company.uaa.service.AppManagerService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/apps")
@Tag(name = "App Manager", description = "Application and Platform Administration")
@SecurityRequirement(name = "bearerAuth")
public class AppManagerController {

    private final AppManagerService appManagerService;

    public AppManagerController(AppManagerService appManagerService) {
        this.appManagerService = appManagerService;
    }

    @GetMapping
    @Operation(summary = "List applications managed by current manager", operationId = "listApps")
    public ResponseEntity<List<AppDto>> listApps() {
        return ResponseEntity.ok(appManagerService.listApps());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create new application", operationId = "createApp")
    public ResponseEntity<AppDto> createApp(@Valid @RequestBody CreateAppRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(appManagerService.createApp(request));
    }
}
