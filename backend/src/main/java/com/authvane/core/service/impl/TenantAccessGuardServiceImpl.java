package com.authvane.core.service.impl;

import com.authvane.core.config.security.AppManagerPrincipal;
import com.authvane.core.config.security.AppUserPrincipal;
import com.authvane.core.controller.ApiException;
import com.authvane.core.controller.ErrorCode;
import com.authvane.core.model.BuiltInRoles;
import com.authvane.core.model.Tenant;
import com.authvane.core.model.TenantStatus;
import com.authvane.core.model.UserStatus;
import com.authvane.core.repository.TenantRepository;
import com.authvane.core.repository.UserRepository;
import com.authvane.core.repository.projection.TenantManagerAccessInfo;
import com.authvane.core.service.AppAccessGuardService;
import com.authvane.core.service.ConsoleClients;
import com.authvane.core.service.TenantAccessGuardService;
import com.authvane.core.service.TenantAccessLevel;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class TenantAccessGuardServiceImpl implements TenantAccessGuardService {

    private final AppAccessGuardService appAccessGuard;
    private final TenantRepository tenantRepository;
    private final UserRepository userRepository;

    /**
     * Verifies access to /api/v1/apps/{appId}/tenants/{tenantId}/** resources and returns the
     * TenantAccessLevel. Throws 403 (or 404 if tenant does not belong to app for AppManager) if
     * access is forbidden.
     */
    public TenantAccessLevel require(UUID appId, UUID tenantId) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) {
            throw new ApiException(ErrorCode.UNAUTHORIZED, "Authentication required");
        }

        Object principal = auth.getPrincipal();
        if (principal instanceof AppManagerPrincipal amp) {
            appAccessGuard.requireMember(appId, amp.appManagerId());
            Tenant tenant =
                    tenantRepository
                            .findById(tenantId)
                            .orElseThrow(
                                    () ->
                                            new ApiException(
                                                    ErrorCode.NOT_FOUND,
                                                    "Tenant not found: " + tenantId));
            if (!tenant.getApp().getId().equals(appId)) {
                throw new ApiException(ErrorCode.NOT_FOUND, "Tenant not found in application");
            }
            return TenantAccessLevel.APP_MANAGER;
        } else if (principal instanceof AppUserPrincipal aup) {
            if (!aup.appId().equals(appId) || !aup.tenantId().equals(tenantId)) {
                throw new ApiException(ErrorCode.FORBIDDEN, "Tenant or application scope mismatch");
            }

            verifyTenantManager(aup, appId, tenantId);

            return TenantAccessLevel.TENANT_MANAGER;
        }

        throw new ApiException(ErrorCode.FORBIDDEN, "Access forbidden");
    }

    public AppUserPrincipal requireTenantManagerOfApp(UUID appId) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof AppUserPrincipal aup)) {
            throw new ApiException(ErrorCode.FORBIDDEN, "Tenant Manager credentials required");
        }
        if (!aup.appId().equals(appId)) {
            throw new ApiException(ErrorCode.FORBIDDEN, "Tenant or application scope mismatch");
        }
        verifyTenantManager(aup, appId, aup.tenantId());
        return aup;
    }

    private void verifyTenantManager(AppUserPrincipal aup, UUID appId, UUID tenantId) {
        TenantManagerAccessInfo info =
                userRepository
                        .findTenantManagerAccessInfo(
                                appId, tenantId, aup.userId(), BuiltInRoles.TENANT_MANAGER)
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                ErrorCode.NOT_FOUND,
                                                "Application not found: " + appId));

        String expectedClientId = ConsoleClients.forApp(info.appSlug());
        if (!expectedClientId.equals(aup.clientId())) {
            throw new ApiException(ErrorCode.FORBIDDEN, "Access allowed only via console client");
        }
        if (info.userId() == null) {
            throw new ApiException(ErrorCode.FORBIDDEN, "User not found");
        }
        if (info.userStatus() != UserStatus.ACTIVE) {
            throw new ApiException(ErrorCode.FORBIDDEN, "User is not active");
        }
        if (info.tenantId() == null) {
            throw new ApiException(ErrorCode.FORBIDDEN, "Tenant not found");
        }
        if (info.tenantStatus() != TenantStatus.ACTIVE) {
            throw new ApiException(ErrorCode.FORBIDDEN, "Tenant is not active");
        }
        if (!appId.equals(info.tenantAppId())) {
            throw new ApiException(ErrorCode.FORBIDDEN, "Tenant does not belong to application");
        }
        if (info.tenantManagerRoleCount() == 0) {
            throw new ApiException(ErrorCode.FORBIDDEN, "User does not have TENANT_MANAGER role");
        }
    }

    public void requireAppManager(UUID appId, UUID tenantId) {
        TenantAccessLevel level = require(appId, tenantId);
        if (level != TenantAccessLevel.APP_MANAGER) {
            throw new ApiException(ErrorCode.FORBIDDEN, "App Manager privilege required");
        }
    }
}
