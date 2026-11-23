package com.company.brehon.service.impl;

import com.company.brehon.config.security.AppManagerPrincipal;
import com.company.brehon.dto.AppResponse;
import com.company.brehon.dto.AppSummaryResponse;
import com.company.brehon.dto.CreateAppRequest;
import com.company.brehon.dto.PagedResponse;
import com.company.brehon.dto.UpdateAppRequest;
import com.company.brehon.model.App;
import com.company.brehon.model.AppMembership;
import com.company.brehon.model.AppStatus;
import com.company.brehon.model.AuditEventType;
import com.company.brehon.model.AuditTargetType;
import com.company.brehon.model.RevocationReason;
import com.company.brehon.repository.AppMembershipRepository;
import com.company.brehon.repository.AppRepository;
import com.company.brehon.repository.RefreshTokenRepository;
import com.company.brehon.service.AfterCommit;
import com.company.brehon.service.AppAccessGuardService;
import com.company.brehon.service.AppIssuerStatusService;
import com.company.brehon.service.AppManagementService;
import com.company.brehon.service.AppProvisioningService;
import com.company.brehon.service.AuditEventService;
import com.company.brehon.service.EmailLinkService;
import com.company.brehon.service.EmailLinkType;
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

        App updated = appRepository.save(app);

        auditEventService.record(
                appId,
                null,
                AuditEventType.APP_UPDATED,
                AuditTargetType.APP,
                appId,
                Map.of(
                        "name",
                        updated.getName(),
                        "emailLinkBaseUrl",
                        updated.getEmailLinkBaseUrl() != null
                                ? updated.getEmailLinkBaseUrl()
                                : "cleared"));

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

    private AppResponse toAppResponse(App app, boolean primaryOwner) {
        String base = app.getEmailLinkBaseUrl();
        String slug = app.getSlug();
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
                .status(app.getStatus())
                .primaryOwner(primaryOwner)
                .createdAt(app.getCreatedAt())
                .updatedAt(app.getUpdatedAt())
                .createdBy(app.getCreatedBy())
                .updatedBy(app.getUpdatedBy())
                .build();
    }
}
