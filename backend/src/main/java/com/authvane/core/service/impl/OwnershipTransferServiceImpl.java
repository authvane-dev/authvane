package com.authvane.core.service.impl;

import com.authvane.core.config.AuthvaneProperties;
import com.authvane.core.controller.ApiException;
import com.authvane.core.controller.ErrorCode;
import com.authvane.core.model.App;
import com.authvane.core.model.AppManager;
import com.authvane.core.model.AppManagerStatus;
import com.authvane.core.model.AppMembership;
import com.authvane.core.model.AppMembershipStatus;
import com.authvane.core.model.AuditEventType;
import com.authvane.core.model.AuditTargetType;
import com.authvane.core.repository.AppMembershipRepository;
import com.authvane.core.repository.AppRepository;
import com.authvane.core.service.AuditEventService;
import com.authvane.core.service.MailMessage;
import com.authvane.core.service.MailService;
import com.authvane.core.service.OwnershipTransferService;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class OwnershipTransferServiceImpl implements OwnershipTransferService {

    private final AppRepository appRepository;
    private final AppMembershipRepository appMembershipRepository;
    private final AuditEventService auditEventService;
    private final MailService mailSender;
    private final AuthvaneProperties authvaneProperties;

    @Transactional
    public void transferOwnership(UUID appId, UUID currentOwnerManagerId, UUID targetManagerId) {
        // 1. Lock the App row to serialize concurrent transfer requests for the same app
        App app =
                appRepository
                        .findByIdForUpdate(appId)
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                ErrorCode.NOT_FOUND,
                                                "Application not found: " + appId));

        AppMembership currentOwnerMembership =
                appMembershipRepository
                        .findByAppIdAndAppManagerId(appId, currentOwnerManagerId)
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                ErrorCode.FORBIDDEN,
                                                "Current manager is not a member of application"));

        if (!currentOwnerMembership.isPrimaryOwner()) {
            throw new ApiException(
                    ErrorCode.FORBIDDEN, "Only Primary Owner can transfer ownership");
        }

        if (currentOwnerManagerId.equals(targetManagerId)) {
            // Already primary owner, no-op
            return;
        }

        AppMembership targetMembership =
                appMembershipRepository
                        .findByAppIdAndAppManagerId(appId, targetManagerId)
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                ErrorCode.NOT_FOUND,
                                                "Target manager membership not found"));

        AppManager targetManager = targetMembership.getAppManager();

        // 2. Validate target status: both account and membership must be ACTIVE
        if (targetMembership.getStatus() != AppMembershipStatus.ACTIVE
                || targetManager.getStatus() != AppManagerStatus.ACTIVE) {
            throw new ApiException(
                    ErrorCode.INVALID_OWNERSHIP_TARGET,
                    "Target manager must have active account and active membership to receive primary ownership");
        }

        // 3. Atomically transfer ownership:
        // First unset old owner to false, then set new owner to true to respect
        // idx_single_primary_owner index
        currentOwnerMembership.setPrimaryOwner(false);
        appMembershipRepository.saveAndFlush(currentOwnerMembership);

        targetMembership.setPrimaryOwner(true);
        appMembershipRepository.saveAndFlush(targetMembership);

        // 4. Record audit event
        auditEventService.recordInNewTransaction(
                appId,
                null,
                AuditEventType.OWNERSHIP_TRANSFERRED,
                AuditTargetType.APP_MANAGER,
                currentOwnerManagerId,
                Map.of(
                        "previousOwnerId", currentOwnerManagerId.toString(),
                        "newOwnerId", targetManagerId.toString()));

        // 5. Send notification email to new owner
        String consoleOrigin =
                authvaneProperties.getConsoleOrigin() != null
                        ? authvaneProperties.getConsoleOrigin()
                        : "http://localhost:4200";
        String appUrl = consoleOrigin + "/admin/apps/" + appId;

        mailSender.send(
                new MailMessage(
                        targetManager.getEmail(),
                        "Authvane Platform",
                        "Primary Ownership Transferred for " + app.getName(),
                        "platform-ownership-transferred",
                        Map.of(
                                "firstName", targetManager.getFirstName(),
                                "appName", app.getName(),
                                "appUrl", appUrl)));

        log.info(
                "Transferred primary ownership of app id={} from manager id={} to manager id={}",
                appId,
                currentOwnerManagerId,
                targetManagerId);
    }
}
