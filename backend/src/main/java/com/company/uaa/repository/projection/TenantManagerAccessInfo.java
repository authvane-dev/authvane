package com.company.uaa.repository.projection;

import com.company.uaa.model.TenantStatus;
import com.company.uaa.model.UserStatus;
import java.util.UUID;

public record TenantManagerAccessInfo(
        String appSlug,
        UUID userId,
        UserStatus userStatus,
        UUID tenantId,
        TenantStatus tenantStatus,
        UUID tenantAppId,
        long tenantManagerRoleCount) {}
