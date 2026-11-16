package com.company.uaa.controller;

import com.company.uaa.dto.*;
import com.company.uaa.service.AuthenticationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Auth", description = "Authentication and Token Management")
public class AuthController {

    private final AuthenticationService authenticationService;

    public AuthController(AuthenticationService authenticationService) {
        this.authenticationService = authenticationService;
    }

    @PostMapping("/login")
    @Operation(summary = "Authenticate user or app manager", operationId = "login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok(authenticationService.login(request));
    }

    @PostMapping("/refresh")
    @Operation(summary = "Refresh access token with refresh token rotation", operationId = "refreshToken")
    public ResponseEntity<AuthResponse> refresh(@Valid @RequestBody RefreshTokenRequest request) {
        return ResponseEntity.ok(authenticationService.refreshToken(request));
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Revoke active refresh token session", operationId = "logout")
    public void logout(@Valid @RequestBody LogoutRequest request) {
        authenticationService.logout(request);
    }

    @PostMapping("/password-reset/request")
    @Operation(summary = "Request password reset email", operationId = "requestPasswordReset")
    public ResponseEntity<MessageResponse> requestPasswordReset(@Valid @RequestBody PasswordResetInitRequest request) {
        return ResponseEntity.ok(authenticationService.requestPasswordReset(request));
    }

    @PostMapping("/password-reset/confirm")
    @Operation(summary = "Reset password with one-time verification token", operationId = "confirmPasswordReset")
    public ResponseEntity<MessageResponse> confirmPasswordReset(@Valid @RequestBody PasswordResetConfirmRequest request) {
        return ResponseEntity.ok(authenticationService.confirmPasswordReset(request));
    }
}
