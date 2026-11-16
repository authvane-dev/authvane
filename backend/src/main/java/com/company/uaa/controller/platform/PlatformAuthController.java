package com.company.uaa.controller.platform;

import com.company.uaa.dto.auth.PasswordResetConfirmRequest;
import com.company.uaa.dto.auth.PasswordResetRequest;
import com.company.uaa.dto.auth.RefreshTokenRequest;
import com.company.uaa.dto.auth.TokenResponse;
import com.company.uaa.dto.auth.VerifyEmailRequest;
import com.company.uaa.dto.platform.PlatformLoginRequest;
import com.company.uaa.dto.platform.PlatformSignupRequest;
import com.company.uaa.service.platform.PlatformAccountService;
import com.company.uaa.service.platform.PlatformLoginService;
import com.company.uaa.service.platform.PlatformSignupService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/platform/auth")
@RequiredArgsConstructor
@Tag(name = "Platform Auth", description = "Platform authentication and registration endpoints for App Managers")
public class PlatformAuthController {

    private final PlatformSignupService platformSignupService;
    private final PlatformLoginService platformLoginService;
    private final PlatformAccountService platformAccountService;

    @PostMapping("/signup")
    @Operation(summary = "Register new App Manager and initial App")
    public ResponseEntity<Void> signup(
            @Valid @RequestBody PlatformSignupRequest request,
            HttpServletRequest servletRequest) {
        platformSignupService.signup(request, getClientIp(servletRequest));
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
            @Valid @RequestBody PlatformLoginRequest request,
            HttpServletRequest servletRequest) {
        TokenResponse response = platformLoginService.login(request, getClientIp(servletRequest));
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
            @Valid @RequestBody PasswordResetRequest request,
            HttpServletRequest servletRequest) {
        platformAccountService.forgotPassword(request.getEmail(), getClientIp(servletRequest));
        return ResponseEntity.accepted().build();
    }

    @PostMapping("/password/reset")
    @Operation(summary = "Reset password using reset token")
    public ResponseEntity<Void> resetPassword(@Valid @RequestBody PasswordResetConfirmRequest request) {
        platformAccountService.resetPassword(request.getToken(), request.getNewPassword());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/invitation/accept")
    @Operation(summary = "Accept platform manager invitation")
    public ResponseEntity<Void> acceptInvitation(@Valid @RequestBody com.company.uaa.dto.common.AcceptInvitationRequest request) {
        platformAccountService.acceptInvitation(request);
        return ResponseEntity.noContent().build();
    }

    private String getClientIp(HttpServletRequest request) {
        String xf = request.getHeader("X-Forwarded-For");
        if (xf != null && !xf.isBlank()) {
            return xf.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
