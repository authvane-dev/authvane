package com.authvane.core.controller;

import com.authvane.core.config.AuthvaneProperties;
import com.authvane.core.config.security.AppManagerPrincipal;
import com.authvane.core.dto.MfaCodeRequest;
import com.authvane.core.dto.MfaDisableRequest;
import com.authvane.core.dto.MfaRecoveryCodesResponse;
import com.authvane.core.dto.MfaSetupResponse;
import com.authvane.core.dto.MfaStatusResponse;
import com.authvane.core.model.AppManager;
import com.authvane.core.model.MfaPolicy;
import com.authvane.core.repository.AppManagerRepository;
import com.authvane.core.service.MailMessage;
import com.authvane.core.service.MailService;
import com.authvane.core.service.MfaFactorService;
import com.authvane.core.service.MfaOwner;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/me/mfa")
@RequiredArgsConstructor
@Tag(name = "Me MFA", description = "Multi-factor authentication self-service for App Managers")
public class MeMfaController {

    private final MfaFactorService mfaFactorService;
    private final AppManagerRepository appManagerRepository;
    private final MailService mailService;
    private final AuthvaneProperties properties;

    @Access(AccessRule.APP_MANAGER)
    @GetMapping
    @Operation(summary = "Get current App Manager MFA status")
    public ResponseEntity<MfaStatusResponse> getStatus(Authentication authentication) {
        MfaOwner owner = ownerFrom(authentication);
        MfaFactorService.MfaStatus status = mfaFactorService.status(owner, platformPolicy());
        return ResponseEntity.ok(
                MfaStatusResponse.builder()
                        .enabled(status.enabled())
                        .method(status.method())
                        .recoveryCodesRemaining(status.recoveryCodesRemaining())
                        .policy(status.policy())
                        .build());
    }

    @Access(AccessRule.APP_MANAGER)
    @PostMapping("/totp/setup")
    @Operation(summary = "Start TOTP setup for the current App Manager")
    public ResponseEntity<MfaSetupResponse> setupTotp(Authentication authentication) {
        MfaOwner owner = ownerFrom(authentication);
        MfaFactorService.MfaSetupResult result =
                mfaFactorService.startSetup(owner, platformPolicy());
        return ResponseEntity.ok(
                MfaSetupResponse.builder()
                        .secret(result.secret())
                        .otpauthUri(result.otpauthUri())
                        .algorithm(result.algorithm())
                        .digits(result.digits())
                        .period(result.period())
                        .build());
    }

    @Access(AccessRule.APP_MANAGER)
    @PostMapping("/totp/confirm")
    @Operation(summary = "Confirm TOTP setup and receive recovery codes")
    public ResponseEntity<MfaRecoveryCodesResponse> confirmTotp(
            Authentication authentication, @Valid @RequestBody MfaCodeRequest request) {
        MfaOwner owner = ownerFrom(authentication);
        List<String> codes = mfaFactorService.confirm(owner, request.getCode());
        return ResponseEntity.ok(MfaRecoveryCodesResponse.builder().recoveryCodes(codes).build());
    }

    @Access(AccessRule.APP_MANAGER)
    @PostMapping("/recovery-codes")
    @Operation(summary = "Regenerate recovery codes for the current App Manager")
    public ResponseEntity<MfaRecoveryCodesResponse> regenerateRecoveryCodes(
            Authentication authentication, @Valid @RequestBody MfaCodeRequest request) {
        MfaOwner owner = ownerFrom(authentication);
        List<String> codes = mfaFactorService.regenerateRecoveryCodes(owner, request.getCode());
        return ResponseEntity.ok(MfaRecoveryCodesResponse.builder().recoveryCodes(codes).build());
    }

    @Access(AccessRule.APP_MANAGER)
    @DeleteMapping
    @Operation(summary = "Turn off MFA for the current App Manager")
    public ResponseEntity<Void> disable(
            Authentication authentication, @RequestBody MfaDisableRequest request) {
        AppManagerPrincipal principal = (AppManagerPrincipal) authentication.getPrincipal();
        MfaOwner owner = new MfaOwner.AppManagerOwner(principal.appManagerId());
        mfaFactorService.disable(
                owner, platformPolicy(), request.getCode(), request.getRecoveryCode());

        appManagerRepository
                .findById(principal.appManagerId())
                .ifPresent(this::sendPlatformMfaDisabledEmail);
        return ResponseEntity.noContent().build();
    }

    private void sendPlatformMfaDisabledEmail(AppManager manager) {
        String firstName =
                manager.getFirstName() != null && !manager.getFirstName().isBlank()
                        ? manager.getFirstName()
                        : "there";
        mailService.send(
                new MailMessage(
                        manager.getEmail(),
                        properties.getMail().getPlatformName(),
                        "Two-step verification turned off",
                        "platform-mfa-disabled",
                        Map.of(
                                "firstName",
                                firstName,
                                "platformName",
                                properties.getMail().getPlatformName(),
                                "reason",
                                "SELF")));
    }

    private MfaOwner ownerFrom(Authentication authentication) {
        AppManagerPrincipal principal = (AppManagerPrincipal) authentication.getPrincipal();
        return new MfaOwner.AppManagerOwner(principal.appManagerId());
    }

    private MfaPolicy platformPolicy() {
        return MfaPolicy.valueOf(properties.getMfa().getPlatformPolicy());
    }
}
