package com.company.uaa.controller;

import com.company.uaa.config.security.AppManagerPrincipal;
import com.company.uaa.config.security.AppUserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/me")
@Tag(name = "Me", description = "Current authenticated principal information")
public class MeController {

    @GetMapping
    @Operation(summary = "Get current authenticated principal")
    public ResponseEntity<Map<String, Object>> me(Authentication authentication) {
        if (authentication == null) {
            return ResponseEntity.status(401).build();
        }
        Object principal = authentication.getPrincipal();
        if (principal instanceof AppManagerPrincipal amp) {
            return ResponseEntity.ok(Map.of(
                    "principalType", "APP_MANAGER",
                    "id", amp.appManagerId().toString()
            ));
        } else if (principal instanceof AppUserPrincipal aup) {
            return ResponseEntity.ok(Map.of(
                    "principalType", "USER",
                    "id", aup.userId().toString(),
                    "appId", aup.appId().toString(),
                    "tenantId", aup.tenantId().toString()
            ));
        }
        return ResponseEntity.ok(Map.of("principalType", "UNKNOWN"));
    }
}
