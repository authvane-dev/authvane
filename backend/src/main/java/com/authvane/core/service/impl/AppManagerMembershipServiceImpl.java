package com.authvane.core.service.impl;

import com.authvane.core.controller.ApiException;
import com.authvane.core.controller.ErrorCode;
import com.authvane.core.dto.ManagerResponse;
import com.authvane.core.dto.PagedResponse;
import com.authvane.core.model.AppManager;
import com.authvane.core.model.AppMembership;
import com.authvane.core.model.AuditEventType;
import com.authvane.core.model.AuditTargetType;
import com.authvane.core.repository.AppMembershipRepository;
import com.authvane.core.service.AppManagerMembershipService;
import com.authvane.core.service.AuditEventService;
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
public class AppManagerMembershipServiceImpl implements AppManagerMembershipService {

    private final AppMembershipRepository appMembershipRepository;
    private final AuditEventService auditEventService;

    @Transactional(readOnly = true)
    public PagedResponse<ManagerResponse> listManagers(UUID appId, Pageable pageable) {
        Page<AppMembership> memberships =
                appMembershipRepository.findByAppIdWithManager(appId, pageable);
        List<ManagerResponse> content = memberships.stream().map(this::mapToResponse).toList();
        return PagedResponse.of(memberships, content);
    }

    @Transactional
    public void removeManager(UUID appId, UUID callerManagerId, UUID targetManagerId) {
        AppMembership callerMembership =
                appMembershipRepository
                        .findByAppIdAndAppManagerId(appId, callerManagerId)
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                ErrorCode.FORBIDDEN,
                                                "Access forbidden to application"));

        AppMembership targetMembership =
                appMembershipRepository
                        .findByAppIdAndAppManagerId(appId, targetManagerId)
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                ErrorCode.NOT_FOUND,
                                                "Target manager membership not found"));

        if (targetMembership.isPrimaryOwner()) {
            throw new ApiException(
                    ErrorCode.OWNER_CANNOT_LEAVE,
                    "Primary Owner cannot leave or be removed from application");
        }

        boolean isCallerPrimaryOwner = callerMembership.isPrimaryOwner();
        boolean isSelfRemoval = callerManagerId.equals(targetManagerId);

        if (!isCallerPrimaryOwner && !isSelfRemoval) {
            throw new ApiException(
                    ErrorCode.FORBIDDEN,
                    "Non-owners can only remove themselves from the application");
        }

        appMembershipRepository.delete(targetMembership);

        auditEventService.recordInNewTransaction(
                appId,
                null,
                AuditEventType.APP_MANAGER_REMOVED,
                AuditTargetType.APP_MANAGER,
                targetManagerId,
                Map.of(
                        "action",
                        isSelfRemoval ? "LEAVE_APP" : "REMOVE_MEMBER",
                        "removedManagerId",
                        targetManagerId.toString()));

        log.info(
                "Removed manager id={} from app id={} by caller id={}",
                targetManagerId,
                appId,
                callerManagerId);
    }

    private ManagerResponse mapToResponse(AppMembership membership) {
        AppManager manager = membership.getAppManager();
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
