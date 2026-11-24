package com.brehon.core.repository.projection;

import com.brehon.core.model.TenantStatus;
import com.brehon.core.model.UserStatus;
import java.util.UUID;

public record TenantManagerAccessInfo(
        String appSlug,
        UUID userId,
        UserStatus userStatus,
        UUID tenantId,
        TenantStatus tenantStatus,
        UUID tenantAppId,
        long tenantManagerRoleCount) {}
