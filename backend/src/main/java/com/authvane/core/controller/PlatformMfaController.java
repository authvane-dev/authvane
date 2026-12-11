package com.authvane.core.controller;

import com.authvane.core.dto.MfaSetupResponse;
import com.authvane.core.dto.MfaTokenRequest;
import com.authvane.core.dto.PlatformMfaVerifyRequest;
import com.authvane.core.dto.TokenResponse;
import com.authvane.core.service.PlatformLoginService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/platform/auth/mfa")
@RequiredArgsConstructor
@SecurityRequirements
@Tag(name = "Platform MFA", description = "Multi-factor authentication during platform sign-in")
public class PlatformMfaController {

    private final PlatformLoginService platformLoginService;
    private final ClientIpResolver clientIpResolver;

    @PostMapping("/totp/setup")
    @Operation(summary = "Start forced TOTP setup during platform sign-in")
    public ResponseEntity<MfaSetupResponse> setupTotp(@Valid @RequestBody MfaTokenRequest request) {
        return ResponseEntity.ok(platformLoginService.setupPlatformMfa(request.getMfaToken()));
    }

    @PostMapping("/verify")
    @Operation(summary = "Complete platform sign-in with a TOTP or recovery code")
    public ResponseEntity<TokenResponse> verify(
            @Valid @RequestBody PlatformMfaVerifyRequest request,
            HttpServletRequest servletRequest) {
        String clientIp = clientIpResolver.resolveClientIp(servletRequest);
        return ResponseEntity.ok(platformLoginService.verifyPlatformMfa(request, clientIp));
    }
}
