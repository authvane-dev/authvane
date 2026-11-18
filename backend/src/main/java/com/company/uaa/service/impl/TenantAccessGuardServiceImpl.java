package com.company.uaa.service.access.impl;

import com.company.uaa.config.security.AppManagerPrincipal;
import com.company.uaa.config.security.AppUserPrincipal;
import com.company.uaa.controller.error.ApiException;
import com.company.uaa.controller.error.ErrorCode;
import com.company.uaa.model.BuiltInRoles;
import com.company.uaa.model.entity.App;
import com.company.uaa.model.entity.Tenant;
import com.company.uaa.model.entity.User;
import com.company.uaa.model.enums.TenantStatus;
import com.company.uaa.model.enums.UserStatus;
import com.company.uaa.repository.AppRepository;
import com.company.uaa.repository.TenantRepository;
import com.company.uaa.repository.UserRepository;
import com.company.uaa.repository.UserRoleRepository;
import com.company.uaa.service.access.AppAccessGuardService;
import com.company.uaa.service.access.TenantAccessGuardService;
import com.company.uaa.service.access.TenantAccessLevel;
import com.company.uaa.service.client.ConsoleClients;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class TenantAccessGuardServiceImpl implements TenantAccessGuardService {

    private final AppAccessGuardService appAccessGuard;
    private final AppRepository appRepository;
    private final TenantRepository tenantRepository;
    private final UserRepository userRepository;
    private final UserRoleRepository userRoleRepository;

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
        App app =
                appRepository
                        .findById(appId)
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                ErrorCode.NOT_FOUND,
                                                "Application not found: " + appId));

        String expectedClientId = ConsoleClients.forApp(app.getSlug());
        if (!expectedClientId.equals(aup.clientId())) {
            throw new ApiException(ErrorCode.FORBIDDEN, "Access allowed only via console client");
        }

        User user =
                userRepository
                        .findById(aup.userId())
                        .orElseThrow(() -> new ApiException(ErrorCode.FORBIDDEN, "User not found"));
        if (user.getStatus() != UserStatus.ACTIVE) {
            throw new ApiException(ErrorCode.FORBIDDEN, "User is not active");
        }

        Tenant tenant =
                tenantRepository
                        .findById(tenantId)
                        .orElseThrow(
                                () -> new ApiException(ErrorCode.FORBIDDEN, "Tenant not found"));
        if (tenant.getStatus() != TenantStatus.ACTIVE) {
            throw new ApiException(ErrorCode.FORBIDDEN, "Tenant is not active");
        }
        if (!tenant.getApp().getId().equals(appId)) {
            throw new ApiException(ErrorCode.FORBIDDEN, "Tenant does not belong to application");
        }

        List<String> roleNames = userRoleRepository.findRoleNamesByUserId(user.getId());
        if (!roleNames.contains(BuiltInRoles.TENANT_MANAGER)) {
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
