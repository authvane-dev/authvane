package com.authvane.core.controller;

import com.authvane.core.config.security.AppUserPrincipal;
import com.authvane.core.dto.MfaCodeRequest;
import com.authvane.core.dto.MfaDisableRequest;
import com.authvane.core.dto.MfaRecoveryCodesResponse;
import com.authvane.core.dto.MfaSetupResponse;
import com.authvane.core.dto.MfaStatusResponse;
import com.authvane.core.model.App;
import com.authvane.core.model.AppStatus;
import com.authvane.core.model.User;
import com.authvane.core.repository.AppRepository;
import com.authvane.core.repository.UserRepository;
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
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/{appSlug}/account/mfa")
@RequiredArgsConstructor
@Tag(name = "Account MFA", description = "Multi-factor authentication self-service for app users")
public class AccountMfaController {

    private final AppRepository appRepository;
    private final UserRepository userRepository;
    private final MfaFactorService mfaFactorService;
    private final MailService mailService;

    @GetMapping
    @Operation(summary = "Get current app user MFA status")
    public ResponseEntity<MfaStatusResponse> getAccountMfaStatus(
            @PathVariable String appSlug, Authentication authentication) {
        App app = requireActiveApp(appSlug);
        AppUserPrincipal principal = requireAppUserPrincipal(authentication, app);
        MfaOwner owner = new MfaOwner.UserOwner(app.getId(), principal.userId());
        MfaFactorService.MfaStatus status = mfaFactorService.status(owner, app.getMfaPolicy());
        return ResponseEntity.ok(
                MfaStatusResponse.builder()
                        .enabled(status.enabled())
                        .method(status.method())
                        .recoveryCodesRemaining(status.recoveryCodesRemaining())
                        .policy(status.policy())
                        .build());
    }

    @PostMapping("/totp/setup")
    @Operation(summary = "Start TOTP setup for the current app user")
    public ResponseEntity<MfaSetupResponse> setupAccountTotp(
            @PathVariable String appSlug, Authentication authentication) {
        App app = requireActiveApp(appSlug);
        AppUserPrincipal principal = requireAppUserPrincipal(authentication, app);
        MfaOwner owner = new MfaOwner.UserOwner(app.getId(), principal.userId());
        MfaFactorService.MfaSetupResult result =
                mfaFactorService.startSetup(owner, app.getMfaPolicy());
        return ResponseEntity.ok(
                MfaSetupResponse.builder()
                        .secret(result.secret())
                        .otpauthUri(result.otpauthUri())
                        .algorithm(result.algorithm())
                        .digits(result.digits())
                        .period(result.period())
                        .build());
    }

    @PostMapping("/totp/confirm")
    @Operation(summary = "Confirm TOTP setup for the current app user and receive recovery codes")
    public ResponseEntity<MfaRecoveryCodesResponse> confirmAccountTotp(
            @PathVariable String appSlug,
            Authentication authentication,
            @Valid @RequestBody MfaCodeRequest request) {
        App app = requireActiveApp(appSlug);
        AppUserPrincipal principal = requireAppUserPrincipal(authentication, app);
        MfaOwner owner = new MfaOwner.UserOwner(app.getId(), principal.userId());
        List<String> codes = mfaFactorService.confirm(owner, request.getCode());
        return ResponseEntity.ok(MfaRecoveryCodesResponse.builder().recoveryCodes(codes).build());
    }

    @PostMapping("/recovery-codes")
    @Operation(summary = "Regenerate recovery codes for the current app user")
    public ResponseEntity<MfaRecoveryCodesResponse> regenerateAccountRecoveryCodes(
            @PathVariable String appSlug,
            Authentication authentication,
            @Valid @RequestBody MfaCodeRequest request) {
        App app = requireActiveApp(appSlug);
        AppUserPrincipal principal = requireAppUserPrincipal(authentication, app);
        MfaOwner owner = new MfaOwner.UserOwner(app.getId(), principal.userId());
        List<String> codes = mfaFactorService.regenerateRecoveryCodes(owner, request.getCode());
        return ResponseEntity.ok(MfaRecoveryCodesResponse.builder().recoveryCodes(codes).build());
    }

    @DeleteMapping
    @Operation(summary = "Turn off MFA for the current app user")
    public ResponseEntity<Void> disableAccountMfa(
            @PathVariable String appSlug,
            Authentication authentication,
            @RequestBody MfaDisableRequest request) {
        App app = requireActiveApp(appSlug);
        AppUserPrincipal principal = requireAppUserPrincipal(authentication, app);
        MfaOwner owner = new MfaOwner.UserOwner(app.getId(), principal.userId());
        mfaFactorService.disable(
                owner, app.getMfaPolicy(), request.getCode(), request.getRecoveryCode());

        userRepository
                .findById(principal.userId())
                .ifPresent(user -> sendAppMfaDisabledEmail(app, user));
        return ResponseEntity.noContent().build();
    }

    private void sendAppMfaDisabledEmail(App app, User user) {
        String firstName =
                user.getFirstName() != null && !user.getFirstName().isBlank()
                        ? user.getFirstName()
                        : "there";
        mailService.send(
                new MailMessage(
                        user.getEmail(),
                        app.getName(),
                        "Two-step verification turned off",
                        "app-mfa-disabled",
                        Map.of(
                                "firstName",
                                firstName,
                                "appName",
                                app.getName(),
                                "reason",
                                "SELF")));
    }

    private App requireActiveApp(String appSlug) {
        return appRepository
                .findBySlug(appSlug)
                .filter(a -> a.getStatus() == AppStatus.ACTIVE)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Application not found"));
    }

    private AppUserPrincipal requireAppUserPrincipal(Authentication authentication, App app) {
        if (authentication == null
                || !(authentication.getPrincipal() instanceof AppUserPrincipal principal)
                || !app.getId().equals(principal.appId())) {
            throw new ApiException(ErrorCode.UNAUTHORIZED, "Valid app user token required");
        }
        return principal;
    }
}
