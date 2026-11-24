package com.brehon.core.service.impl;

import com.brehon.core.config.BrehonProperties;
import com.brehon.core.controller.ApiException;
import com.brehon.core.controller.ErrorCode;
import com.brehon.core.model.App;
import com.brehon.core.model.AppManager;
import com.brehon.core.model.AppManagerStatus;
import com.brehon.core.model.AppMembership;
import com.brehon.core.model.AppMembershipStatus;
import com.brehon.core.model.AuditEventType;
import com.brehon.core.model.AuditTargetType;
import com.brehon.core.repository.AppMembershipRepository;
import com.brehon.core.repository.AppRepository;
import com.brehon.core.service.AuditEventService;
import com.brehon.core.service.MailMessage;
import com.brehon.core.service.MailService;
import com.brehon.core.service.OwnershipTransferService;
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
    private final BrehonProperties brehonProperties;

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
                brehonProperties.getConsoleOrigin() != null
                        ? brehonProperties.getConsoleOrigin()
                        : "http://localhost:4200";
        String appUrl = consoleOrigin + "/admin/apps/" + appId;

        mailSender.send(
                new MailMessage(
                        targetManager.getEmail(),
                        "Brehon Platform",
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
