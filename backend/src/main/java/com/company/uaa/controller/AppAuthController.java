package com.company.uaa.controller.auth;

import com.company.uaa.controller.support.ClientIpResolver;
import com.company.uaa.dto.auth.AppForgotPasswordRequest;
import com.company.uaa.dto.auth.AppLoginRequest;
import com.company.uaa.dto.auth.AppRefreshRequest;
import com.company.uaa.dto.auth.AppRegisterRequest;
import com.company.uaa.dto.auth.PasswordResetConfirmRequest;
import com.company.uaa.dto.auth.TokenResponse;
import com.company.uaa.dto.auth.VerifyEmailRequest;
import com.company.uaa.dto.common.AcceptInvitationRequest;
import com.company.uaa.service.auth.AppAccountService;
import com.company.uaa.service.auth.AppLoginService;
import com.company.uaa.service.auth.AppRegistrationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/{appSlug}/auth")
@RequiredArgsConstructor
@Tag(
        name = "App Auth",
        description = "End user and tenant manager authentication endpoints scoped to an App")
public class AppAuthController {

    private final AppLoginService appLoginService;
    private final AppAccountService appAccountService;
    private final AppRegistrationService appRegistrationService;
    private final ClientIpResolver clientIpResolver;

    @PostMapping("/register")
    @Operation(summary = "Register a new user account under a tenant", operationId = "appRegister")
    public ResponseEntity<Void> register(
            @PathVariable String appSlug,
            @Valid @RequestBody AppRegisterRequest request,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false)
                    String authorizationHeader,
            @RequestHeader(value = "Origin", required = false) String originHeader,
            HttpServletRequest servletRequest) {
        String clientIp = clientIpResolver.resolveClientIp(servletRequest);
        appRegistrationService.register(
                appSlug, request, authorizationHeader, originHeader, clientIp);
        return ResponseEntity.accepted().build();
    }

    @PostMapping("/verify-email")
    @Operation(summary = "Verify app user email address", operationId = "appVerifyEmail")
    public ResponseEntity<Void> verifyEmail(
            @PathVariable String appSlug, @Valid @RequestBody VerifyEmailRequest request) {
        appAccountService.verifyEmail(appSlug, request);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/login")
    @Operation(summary = "Log in as App user", operationId = "appLogin")
    public ResponseEntity<TokenResponse> login(
            @PathVariable String appSlug,
            @Valid @RequestBody AppLoginRequest request,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false)
                    String authorizationHeader,
            @RequestHeader(value = "Origin", required = false) String originHeader,
            HttpServletRequest servletRequest) {
        String clientIp = clientIpResolver.resolveClientIp(servletRequest);
        TokenResponse response =
                appLoginService.login(
                        appSlug, request, authorizationHeader, originHeader, clientIp);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/refresh")
    @Operation(
            summary = "Rotate refresh token and issue new app access token",
            operationId = "appRefresh")
    public ResponseEntity<TokenResponse> refresh(
            @PathVariable String appSlug,
            @Valid @RequestBody AppRefreshRequest request,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false)
                    String authorizationHeader,
            @RequestHeader(value = "Origin", required = false) String originHeader) {
        TokenResponse response =
                appLoginService.refresh(appSlug, request, authorizationHeader, originHeader);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/logout")
    @Operation(summary = "Log out app user session", operationId = "appLogout")
    public ResponseEntity<Void> logout(
            @PathVariable String appSlug,
            @Valid @RequestBody AppRefreshRequest request,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false)
                    String authorizationHeader,
            @RequestHeader(value = "Origin", required = false) String originHeader) {
        appLoginService.logout(appSlug, request, authorizationHeader, originHeader);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/password/forgot")
    @Operation(
            summary = "Request password reset email for app user",
            operationId = "appForgotPassword")
    public ResponseEntity<Void> forgotPassword(
            @PathVariable String appSlug,
            @Valid @RequestBody AppForgotPasswordRequest request,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false)
                    String authorizationHeader,
            @RequestHeader(value = "Origin", required = false) String originHeader,
            HttpServletRequest servletRequest) {
        String clientIp = clientIpResolver.resolveClientIp(servletRequest);
        appAccountService.forgotPassword(
                appSlug, request, authorizationHeader, originHeader, clientIp);
        return ResponseEntity.accepted().build();
    }

    @PostMapping("/password/reset")
    @Operation(
            summary = "Reset app user password using reset token",
            operationId = "appResetPassword")
    public ResponseEntity<Void> resetPassword(
            @PathVariable String appSlug, @Valid @RequestBody PasswordResetConfirmRequest request) {
        appAccountService.resetPassword(appSlug, request);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/invitation/accept")
    @Operation(summary = "Accept app user invitation", operationId = "appAcceptInvitation")
    public ResponseEntity<Void> acceptInvitation(
            @PathVariable String appSlug, @Valid @RequestBody AcceptInvitationRequest request) {
        appAccountService.acceptInvitation(appSlug, request);
        return ResponseEntity.noContent().build();
    }
}
