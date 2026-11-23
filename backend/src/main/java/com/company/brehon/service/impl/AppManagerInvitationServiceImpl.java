package com.company.brehon.service.impl;

import com.company.brehon.config.BrehonProperties;
import com.company.brehon.controller.ApiException;
import com.company.brehon.controller.ErrorCode;
import com.company.brehon.dto.InviteManagerRequest;
import com.company.brehon.dto.ManagerResponse;
import com.company.brehon.model.App;
import com.company.brehon.model.AppManager;
import com.company.brehon.model.AppManagerStatus;
import com.company.brehon.model.AppMembership;
import com.company.brehon.model.AppMembershipStatus;
import com.company.brehon.model.AuditEventType;
import com.company.brehon.model.AuditTargetType;
import com.company.brehon.model.VerificationTokenType;
import com.company.brehon.repository.AppManagerRepository;
import com.company.brehon.repository.AppMembershipRepository;
import com.company.brehon.repository.AppRepository;
import com.company.brehon.service.AppManagerInvitationService;
import com.company.brehon.service.AuditEventService;
import com.company.brehon.service.EmailLinkService;
import com.company.brehon.service.EmailLinkType;
import com.company.brehon.service.MailMessage;
import com.company.brehon.service.MailService;
import com.company.brehon.service.VerificationOwner;
import com.company.brehon.service.VerificationTokenService;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class AppManagerInvitationServiceImpl implements AppManagerInvitationService {

    private final AppRepository appRepository;
    private final AppManagerRepository appManagerRepository;
    private final AppMembershipRepository appMembershipRepository;
    private final VerificationTokenService verificationTokenService;
    private final EmailLinkService emailLinkBuilder;
    private final MailService mailSender;
    private final BrehonProperties brehonProperties;
    private final AuditEventService auditEventService;

    @Transactional
    public ManagerResponse inviteManager(
            UUID appId, UUID inviterManagerId, InviteManagerRequest request) {
        App app =
                appRepository
                        .findById(appId)
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                ErrorCode.NOT_FOUND,
                                                "Application not found: " + appId));

        AppManager inviter =
                appManagerRepository
                        .findById(inviterManagerId)
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                ErrorCode.NOT_FOUND,
                                                "Inviter manager not found: " + inviterManagerId));

        String normalizedEmail = request.email().trim().toLowerCase();
        Optional<AppManager> existingOpt = appManagerRepository.findByEmail(normalizedEmail);

        if (existingOpt.isPresent()) {
            AppManager existing = existingOpt.get();

            if (existing.getStatus() == AppManagerStatus.DISABLED) {
                throw new ApiException(
                        ErrorCode.ACCOUNT_DISABLED, "Cannot invite disabled account");
            }

            Optional<AppMembership> existingMembership =
                    appMembershipRepository.findByAppIdAndAppManagerId(appId, existing.getId());
            if (existingMembership.isPresent()) {
                throw new ApiException(
                        ErrorCode.ALREADY_MEMBER,
                        "Manager is already a member of this application");
            }

            if (existing.getStatus() == AppManagerStatus.ACTIVE) {
                // Flow C: Account is ACTIVE -> Create ACTIVE membership directly and send
                // notification email
                AppMembership membership =
                        AppMembership.builder()
                                .app(app)
                                .appManager(existing)
                                .primaryOwner(false)
                                .status(AppMembershipStatus.ACTIVE)
                                .invitedBy(inviter)
                                .build();
                membership = appMembershipRepository.saveAndFlush(membership);

                auditEventService.record(
                        appId,
                        null,
                        AuditEventType.APP_MANAGER_INVITED,
                        AuditTargetType.APP_MANAGER,
                        existing.getId(),
                        Map.of("email", existing.getEmail()));

                String consoleOrigin =
                        brehonProperties.getConsoleOrigin() != null
                                ? brehonProperties.getConsoleOrigin()
                                : "http://localhost:4200";
                String consoleUrl = consoleOrigin + "/admin/apps/" + app.getId();

                mailSender.send(
                        new MailMessage(
                                existing.getEmail(),
                                "Brehon Platform",
                                "You have been added to " + app.getName(),
                                "platform-added-to-app",
                                Map.of(
                                        "firstName", existing.getFirstName(),
                                        "appName", app.getName(),
                                        "consoleUrl", consoleUrl)));

                log.info("Added active manager id={} to app id={}", existing.getId(), app.getId());
                return mapToResponse(membership, existing);
            } else {
                // Flow B: Account is INVITED or PENDING_VERIFICATION -> Add INVITED membership and
                // issue new invitation token
                AppMembership membership =
                        AppMembership.builder()
                                .app(app)
                                .appManager(existing)
                                .primaryOwner(false)
                                .status(AppMembershipStatus.INVITED)
                                .invitedBy(inviter)
                                .build();
                membership = appMembershipRepository.saveAndFlush(membership);

                auditEventService.record(
                        appId,
                        null,
                        AuditEventType.APP_MANAGER_INVITED,
                        AuditTargetType.APP_MANAGER,
                        existing.getId(),
                        Map.of("email", existing.getEmail()));

                String rawToken =
                        verificationTokenService.issue(
                                VerificationTokenType.INVITATION,
                                new VerificationOwner.AppManagerOwner(existing.getId()));

                String invitationUrl =
                        emailLinkBuilder.forPlatform(EmailLinkType.ACCEPT_INVITATION, rawToken);

                mailSender.send(
                        new MailMessage(
                                existing.getEmail(),
                                "Brehon Platform",
                                "You're invited to manage " + app.getName(),
                                "platform-invitation",
                                Map.of(
                                        "firstName", existing.getFirstName(),
                                        "appName", app.getName(),
                                        "invitationUrl", invitationUrl)));

                log.info(
                        "Invited existing manager id={} to app id={}",
                        existing.getId(),
                        app.getId());
                return mapToResponse(membership, existing);
            }
        } else {
            // Flow A: No account exists -> Create INVITED account, INVITED membership, and 72h
            // invitation token
            AppManager newManager =
                    AppManager.builder()
                            .email(normalizedEmail)
                            .firstName(request.firstName().trim())
                            .lastName(request.lastName().trim())
                            .status(AppManagerStatus.INVITED)
                            .build();
            newManager = appManagerRepository.saveAndFlush(newManager);

            AppMembership membership =
                    AppMembership.builder()
                            .app(app)
                            .appManager(newManager)
                            .primaryOwner(false)
                            .status(AppMembershipStatus.INVITED)
                            .invitedBy(inviter)
                            .build();
            membership = appMembershipRepository.saveAndFlush(membership);

            auditEventService.record(
                    appId,
                    null,
                    AuditEventType.APP_MANAGER_INVITED,
                    AuditTargetType.APP_MANAGER,
                    newManager.getId(),
                    Map.of("email", newManager.getEmail()));

            String rawToken =
                    verificationTokenService.issue(
                            VerificationTokenType.INVITATION,
                            new VerificationOwner.AppManagerOwner(newManager.getId()));

            String invitationUrl =
                    emailLinkBuilder.forPlatform(EmailLinkType.ACCEPT_INVITATION, rawToken);

            mailSender.send(
                    new MailMessage(
                            newManager.getEmail(),
                            "Brehon Platform",
                            "You're invited to manage " + app.getName(),
                            "platform-invitation",
                            Map.of(
                                    "firstName", newManager.getFirstName(),
                                    "appName", app.getName(),
                                    "invitationUrl", invitationUrl)));

            log.info(
                    "Created new invited manager id={} for app id={}",
                    newManager.getId(),
                    app.getId());
            return mapToResponse(membership, newManager);
        }
    }

    private ManagerResponse mapToResponse(AppMembership membership, AppManager manager) {
        return ManagerResponse.builder()
                .id(membership.getId())
                .appManagerId(manager.getId())
                .email(manager.getEmail())
                .firstName(manager.getFirstName())
                .lastName(manager.getLastName())
                .status(membership.getStatus())
                .primaryOwner(membership.isPrimaryOwner())
                .invitedAt(membership.getCreatedAt())
                .invitedById(
                        membership.getInvitedBy() != null
                                ? membership.getInvitedBy().getId()
                                : null)
                .build();
    }
}
