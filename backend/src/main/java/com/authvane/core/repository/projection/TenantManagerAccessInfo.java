package com.authvane.core.repository.projection;

import com.authvane.core.model.TenantStatus;
import com.authvane.core.model.UserStatus;
import java.util.UUID;

public record TenantManagerAccessInfo(
        String appSlug,
        UUID userId,
        UserStatus userStatus,
        UUID tenantId,
        TenantStatus tenantStatus,
        UUID tenantAppId,
        long tenantManagerRoleCount) {}
