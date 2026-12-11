package com.authvane.core.service.impl;

import com.authvane.core.config.AuthvaneProperties;
import com.authvane.core.config.security.AppManagerPrincipal;
import com.authvane.core.controller.ApiException;
import com.authvane.core.controller.ErrorCode;
import com.authvane.core.dto.AppResponse;
import com.authvane.core.dto.AppSummaryResponse;
import com.authvane.core.dto.AppTurnstileRequest;
import com.authvane.core.dto.CreateAppRequest;
import com.authvane.core.dto.PagedResponse;
import com.authvane.core.dto.UpdateAppRequest;
import com.authvane.core.model.App;
import com.authvane.core.model.AppMembership;
import com.authvane.core.model.AppStatus;
import com.authvane.core.model.AuditEventType;
import com.authvane.core.model.AuditTargetType;
import com.authvane.core.model.RevocationReason;
import com.authvane.core.repository.AppMembershipRepository;
import com.authvane.core.repository.AppRepository;
import com.authvane.core.repository.RefreshTokenRepository;
import com.authvane.core.service.AfterCommit;
import com.authvane.core.service.AppAccessGuardService;
import com.authvane.core.service.AppIssuerStatusService;
import com.authvane.core.service.AppManagementService;
import com.authvane.core.service.AppProvisioningService;
import com.authvane.core.service.AuditEventService;
import com.authvane.core.service.EmailLinkService;
import com.authvane.core.service.EmailLinkType;
import com.authvane.core.service.KeyEncryptionService;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class AppManagementServiceImpl implements AppManagementService {

    private final AppRepository appRepository;
    private final AppMembershipRepository appMembershipRepository;
    private final AppProvisioningService appProvisioningService;
    private final RefreshTokenRepository refreshTokenRepository;
    private final AppAccessGuardService appAccessGuard;
    private final AuditEventService auditEventService;
    private final EmailLinkService emailLinkBuilder;
    private final AppIssuerStatusService appIssuerStatus;
    private final KeyEncryptionService keyEncryptionService;
    private final AuthvaneProperties authvaneProperties;
    private final Clock clock;

    @Transactional(readOnly = true)
    public PagedResponse<AppSummaryResponse> listAppsForCurrentManager(Pageable pageable) {
        AppManagerPrincipal principal = appAccessGuard.getCurrentAppManagerPrincipal();
        Page<AppMembership> memberships =
                appMembershipRepository.findActiveWithAppByAppManagerId(
                        principal.appManagerId(), pageable);

        List<AppSummaryResponse> content =
                memberships.getContent().stream()
                        .map(
                                m ->
                                        AppSummaryResponse.builder()
                                                .id(m.getApp().getId())
                                                .slug(m.getApp().getSlug())
                                                .name(m.getApp().getName())
                                                .status(m.getApp().getStatus())
                                                .primaryOwner(m.isPrimaryOwner())
                                                .build())
                        .toList();

        return PagedResponse.of(memberships, content);
    }

    @Transactional(readOnly = true)
    public AppResponse getApp(UUID appId) {
        AppMembership membership = appAccessGuard.requireMember(appId);
        return toAppResponse(membership.getApp(), membership.isPrimaryOwner());
    }

    @Transactional
    public AppResponse createApp(CreateAppRequest request) {
        AppManagerPrincipal principal = appAccessGuard.getCurrentAppManagerPrincipal();
        App app =
                appProvisioningService.createApp(
                        principal.appManagerId(), request.getName(), request.getSlug());

        if (request.getDescription() != null || request.getEmailLinkBaseUrl() != null) {
            app.setDescription(request.getDescription());
            app.setEmailLinkBaseUrl(request.getEmailLinkBaseUrl());
            app = appRepository.save(app);
        }

        return toAppResponse(app, true);
    }

    @Transactional
    public AppResponse updateApp(UUID appId, UpdateAppRequest request) {
        AppMembership membership = appAccessGuard.requireMember(appId);
        App app = membership.getApp();

        if (request.getName() != null && !request.getName().isBlank()) {
            app.setName(request.getName().trim());
        }
        if (request.getDescription() != null) {
            app.setDescription(request.getDescription().trim());
        }
        if (request.getEmailLinkBaseUrl() != null) {
            String trimmed = request.getEmailLinkBaseUrl().trim();
            app.setEmailLinkBaseUrl(trimmed.isEmpty() ? null : trimmed);
        }
        boolean mfaPolicyChanged = false;
        if (request.getMfaPolicy() != null && request.getMfaPolicy() != app.getMfaPolicy()) {
            app.setMfaPolicy(request.getMfaPolicy());
            mfaPolicyChanged = true;
        }

        App updated = appRepository.save(app);

        java.util.Map<String, Object> auditDetails = new java.util.LinkedHashMap<>();
        auditDetails.put("name", updated.getName());
        auditDetails.put(
                "emailLinkBaseUrl",
                updated.getEmailLinkBaseUrl() != null ? updated.getEmailLinkBaseUrl() : "cleared");
        if (mfaPolicyChanged) {
            auditDetails.put("mfaPolicy", updated.getMfaPolicy().name());
        }

        auditEventService.record(
                appId, null, AuditEventType.APP_UPDATED, AuditTargetType.APP, appId, auditDetails);

        return toAppResponse(updated, membership.isPrimaryOwner());
    }

    @Transactional
    public void disableApp(UUID appId) {
        AppMembership membership = appAccessGuard.requirePrimaryOwner(appId);
        App app = membership.getApp();
        app.setStatus(AppStatus.DISABLED);
        appRepository.save(app);

        AfterCommit.run(() -> appIssuerStatus.evict(app.getSlug()));

        // Revoke all refresh tokens for this app
        refreshTokenRepository.revokeByAppId(appId, RevocationReason.APP_DISABLED, clock.instant());

        auditEventService.recordInNewTransaction(
                appId,
                null,
                AuditEventType.APP_DISABLED,
                AuditTargetType.APP,
                appId,
                Map.of(
                        "action",
                        "disable",
                        "byAppManager",
                        membership.getAppManager().getId().toString()));

        log.info(
                "App id={} disabled by primary owner id={}",
                appId,
                membership.getAppManager().getId());
    }

    @Transactional
    public void enableApp(UUID appId) {
        AppMembership membership = appAccessGuard.requirePrimaryOwner(appId);
        App app = membership.getApp();
        app.setStatus(AppStatus.ACTIVE);
        appRepository.save(app);

        AfterCommit.run(() -> appIssuerStatus.evict(app.getSlug()));

        auditEventService.record(
                appId, null, AuditEventType.APP_ENABLED, AuditTargetType.APP, appId, Map.of());

        log.info(
                "App id={} enabled by primary owner id={}",
                appId,
                membership.getAppManager().getId());
    }

    @Override
    @Transactional
    public void configureTurnstile(UUID appId, AppTurnstileRequest request) {
        AppMembership membership = appAccessGuard.requireMember(appId);
        String instanceSecret = authvaneProperties.getTurnstile().getSecretKey();
        if (instanceSecret == null || instanceSecret.isBlank()) {
            throw new ApiException(
                    ErrorCode.VALIDATION_FAILED, "Configure the instance Turnstile keys first.");
        }

        String siteKey = request.getSiteKey().trim();
        String secretKey = request.getSecretKey().trim();
        if (siteKey.isEmpty() || secretKey.isEmpty()) {
            throw new ApiException(
                    ErrorCode.VALIDATION_FAILED, "Site key and secret key are required.");
        }
        if (siteKey.length() > 100 || secretKey.length() > 200) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "Turnstile key exceeds max length");
        }

        App app = membership.getApp();
        app.setTurnstileSiteKey(siteKey);
        app.setTurnstileSecretKeyEncrypted(
                keyEncryptionService.encrypt(
                        secretKey.getBytes(StandardCharsets.UTF_8),
                        TurnstileGuardServiceImpl.associatedDataForApp(app.getId())));
        appRepository.save(app);

        auditEventService.record(
                appId,
                null,
                AuditEventType.APP_UPDATED,
                AuditTargetType.APP,
                appId,
                Map.of("turnstile", "ENABLED"));
    }

    @Override
    @Transactional
    public void removeTurnstile(UUID appId) {
        AppMembership membership = appAccessGuard.requireMember(appId);
        App app = membership.getApp();
        boolean wasEnabled =
                app.getTurnstileSiteKey() != null || app.getTurnstileSecretKeyEncrypted() != null;
        app.setTurnstileSiteKey(null);
        app.setTurnstileSecretKeyEncrypted(null);
        appRepository.save(app);

        if (wasEnabled) {
            auditEventService.record(
                    appId,
                    null,
                    AuditEventType.APP_UPDATED,
                    AuditTargetType.APP,
                    appId,
                    Map.of("turnstile", "DISABLED"));
        }
    }

    private AppResponse toAppResponse(App app, boolean primaryOwner) {
        String base = app.getEmailLinkBaseUrl();
        String slug = app.getSlug();
        boolean turnstileEnabled =
                app.getTurnstileSiteKey() != null && app.getTurnstileSecretKeyEncrypted() != null;
        return AppResponse.builder()
                .id(app.getId())
                .slug(slug)
                .name(app.getName())
                .description(app.getDescription())
                .emailLinkBaseUrl(base)
                .verifyEmailUrl(emailLinkBuilder.urlForApp(slug, base, EmailLinkType.VERIFY_EMAIL))
                .resetPasswordUrl(
                        emailLinkBuilder.urlForApp(slug, base, EmailLinkType.RESET_PASSWORD))
                .acceptInvitationUrl(
                        emailLinkBuilder.urlForApp(slug, base, EmailLinkType.ACCEPT_INVITATION))
                .turnstileSiteKey(app.getTurnstileSiteKey())
                .turnstileEnabled(turnstileEnabled)
                .mfaPolicy(app.getMfaPolicy())
                .status(app.getStatus())
                .primaryOwner(primaryOwner)
                .createdAt(app.getCreatedAt())
                .updatedAt(app.getUpdatedAt())
                .createdBy(app.getCreatedBy())
                .updatedBy(app.getUpdatedBy())
                .build();
    }
}
