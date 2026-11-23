package com.company.brehon.repository.projection;

import com.company.brehon.model.TenantStatus;
import com.company.brehon.model.UserStatus;
import java.util.UUID;

public record TenantManagerAccessInfo(
        String appSlug,
        UUID userId,
        UserStatus userStatus,
        UUID tenantId,
        TenantStatus tenantStatus,
        UUID tenantAppId,
        long tenantManagerRoleCount) {}
