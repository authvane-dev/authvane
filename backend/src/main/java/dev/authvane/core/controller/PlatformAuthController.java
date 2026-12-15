package dev.authvane.core.controller;

import dev.authvane.core.dto.AcceptInvitationRequest;
import dev.authvane.core.dto.PasswordResetConfirmRequest;
import dev.authvane.core.dto.PasswordResetRequest;
import dev.authvane.core.dto.PlatformLoginRequest;
import dev.authvane.core.dto.PlatformSignupRequest;
import dev.authvane.core.dto.RefreshTokenRequest;
import dev.authvane.core.dto.TokenResponse;
import dev.authvane.core.dto.VerifyEmailRequest;
import dev.authvane.core.model.TurnstileAction;
import dev.authvane.core.service.PlatformAccountService;
import dev.authvane.core.service.PlatformLoginService;
import dev.authvane.core.service.PlatformSignupService;
import dev.authvane.core.service.TurnstileGuardService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/v1/platform/auth")
@RequiredArgsConstructor
@SecurityRequirements
@Tag(
        name = "Platform Auth",
        description = "Platform authentication and registration endpoints for App Managers")
public class PlatformAuthController {

    private final PlatformSignupService platformSignupService;
    private final PlatformLoginService platformLoginService;
    private final PlatformAccountService platformAccountService;
    private final TurnstileGuardService turnstileGuardService;
    private final ClientIpResolver clientIpResolver;

    @PostMapping("/signup")
    @Operation(summary = "Register new App Manager and initial App")
    public ResponseEntity<Void> signup(
            @Valid @RequestBody PlatformSignupRequest request, HttpServletRequest servletRequest) {
        platformSignupService.ensureSignupOpen();
        String clientIp = clientIpResolver.resolveClientIp(servletRequest);
        turnstileGuardService.verifyPlatform(
                TurnstileAction.SIGNUP, request.getTurnstileToken(), clientIp);
        platformSignupService.signup(request, clientIp);
        return ResponseEntity.accepted().build();
    }

    @PostMapping("/verify-email")
    @Operation(summary = "Verify App Manager email using token")
    public ResponseEntity<Void> verifyEmail(@Valid @RequestBody VerifyEmailRequest request) {
        platformAccountService.verifyEmail(request.getToken());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/login")
    @Operation(summary = "Log in as App Manager")
    public ResponseEntity<TokenResponse> login(
            @Valid @RequestBody PlatformLoginRequest request, HttpServletRequest servletRequest) {
        String clientIp = clientIpResolver.resolveClientIp(servletRequest);
        turnstileGuardService.verifyPlatform(
                TurnstileAction.LOGIN, request.getTurnstileToken(), clientIp);
        TokenResponse response = platformLoginService.login(request, clientIp);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/refresh")
    @Operation(summary = "Rotate refresh token and issue new platform access token")
    public ResponseEntity<TokenResponse> refresh(@Valid @RequestBody RefreshTokenRequest request) {
        TokenResponse response = platformLoginService.refresh(request.getRefreshToken());
        return ResponseEntity.ok(response);
    }

    @PostMapping("/logout")
    @Operation(summary = "Log out platform session")
    public ResponseEntity<Void> logout(@Valid @RequestBody RefreshTokenRequest request) {
        platformLoginService.logout(request.getRefreshToken());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/password/forgot")
    @Operation(summary = "Request password reset email")
    public ResponseEntity<Void> forgotPassword(
            @Valid @RequestBody PasswordResetRequest request, HttpServletRequest servletRequest) {
        String clientIp = clientIpResolver.resolveClientIp(servletRequest);
        turnstileGuardService.verifyPlatform(
                TurnstileAction.FORGOT_PASSWORD, request.getTurnstileToken(), clientIp);
        platformAccountService.forgotPassword(request.getEmail(), clientIp);
        return ResponseEntity.accepted().build();
    }

    @PostMapping("/password/reset")
    @Operation(summary = "Reset password using reset token")
    public ResponseEntity<Void> resetPassword(
            @Valid @RequestBody PasswordResetConfirmRequest request) {
        platformAccountService.resetPassword(request.getToken(), request.getNewPassword());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/invitation/accept")
    @Operation(summary = "Accept platform manager invitation")
    public ResponseEntity<Void> acceptInvitation(
            @Valid @RequestBody AcceptInvitationRequest request) {
        platformAccountService.acceptInvitation(request);
        return ResponseEntity.noContent().build();
    }
}
