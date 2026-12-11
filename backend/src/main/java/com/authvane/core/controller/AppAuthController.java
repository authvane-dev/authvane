package com.authvane.core.controller;

import com.authvane.core.dto.AcceptInvitationRequest;
import com.authvane.core.dto.AppForgotPasswordRequest;
import com.authvane.core.dto.AppLogoutRequest;
import com.authvane.core.dto.AppMfaSetupRequest;
import com.authvane.core.dto.AppRegisterRequest;
import com.authvane.core.dto.LogoutResponse;
import com.authvane.core.dto.MfaSetupResponse;
import com.authvane.core.dto.PasswordGrantRequest;
import com.authvane.core.dto.PasswordResetConfirmRequest;
import com.authvane.core.dto.TokenRequest;
import com.authvane.core.dto.TokenResponse;
import com.authvane.core.dto.VerifyEmailRequest;
import com.authvane.core.model.TurnstileAction;
import com.authvane.core.service.AppAccountService;
import com.authvane.core.service.AppLoginService;
import com.authvane.core.service.AppRegistrationService;
import com.authvane.core.service.TokenGrantService;
import com.authvane.core.service.TurnstileGuardService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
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
@RequestMapping("/v1/{appSlug}/auth")
@RequiredArgsConstructor
@SecurityRequirements
@Tag(
        name = "App Auth",
        description = "End user and tenant manager authentication endpoints scoped to an App")
public class AppAuthController {

    private final AppLoginService appLoginService;
    private final AppAccountService appAccountService;
    private final AppRegistrationService appRegistrationService;
    private final TokenGrantService tokenGrantService;
    private final TurnstileGuardService turnstileGuardService;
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
        turnstileGuardService.verifyApp(
                appSlug,
                request.getClientId(),
                TurnstileAction.REGISTER,
                request.getTurnstileToken(),
                clientIp);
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

    @PostMapping("/token")
    @Operation(summary = "Issue app tokens for any supported grant type", operationId = "appToken")
    @ApiResponse(responseCode = "200", description = "Tokens issued")
    @ApiResponse(responseCode = "400", description = "Unsupported grant type or invalid request")
    @ApiResponse(responseCode = "401", description = "Invalid credentials or invalid grant")
    public ResponseEntity<TokenResponse> token(
            @PathVariable String appSlug,
            @Valid @RequestBody TokenRequest request,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false)
                    String authorizationHeader,
            @RequestHeader(value = "Origin", required = false) String originHeader,
            HttpServletRequest servletRequest) {
        String clientIp = clientIpResolver.resolveClientIp(servletRequest);
        if (request instanceof PasswordGrantRequest passwordGrantRequest) {
            turnstileGuardService.verifyApp(
                    appSlug,
                    passwordGrantRequest.clientId(),
                    TurnstileAction.LOGIN,
                    passwordGrantRequest.turnstileToken(),
                    clientIp);
        }
        TokenResponse response =
                tokenGrantService.issue(
                        appSlug, request, authorizationHeader, originHeader, clientIp);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/mfa/totp/setup")
    @Operation(
            summary = "Start forced TOTP setup during app sign-in",
            operationId = "appMfaTotpSetup")
    public ResponseEntity<MfaSetupResponse> setupMfaTotp(
            @PathVariable String appSlug,
            @Valid @RequestBody AppMfaSetupRequest request,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false)
                    String authorizationHeader,
            @RequestHeader(value = "Origin", required = false) String originHeader) {
        return ResponseEntity.ok(
                appLoginService.setupAppMfa(appSlug, request, authorizationHeader, originHeader));
    }

    @PostMapping("/logout")
    @Operation(summary = "Log out app user session", operationId = "appLogout")
    public ResponseEntity<LogoutResponse> logout(
            @PathVariable String appSlug,
            @Valid @RequestBody AppLogoutRequest request,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false)
                    String authorizationHeader,
            @RequestHeader(value = "Origin", required = false) String originHeader) {
        return ResponseEntity.ok(
                appLoginService.logout(appSlug, request, authorizationHeader, originHeader));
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
        turnstileGuardService.verifyApp(
                appSlug,
                request.getClientId(),
                TurnstileAction.FORGOT_PASSWORD,
                request.getTurnstileToken(),
                clientIp);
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
