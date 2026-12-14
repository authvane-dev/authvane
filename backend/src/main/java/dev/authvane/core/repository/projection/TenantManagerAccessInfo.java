package dev.authvane.core.repository.projection;

import dev.authvane.core.model.TenantStatus;
import dev.authvane.core.model.UserStatus;
import java.util.UUID;

public record TenantManagerAccessInfo(
        String appSlug,
        UUID userId,
        UserStatus userStatus,
        UUID tenantId,
        TenantStatus tenantStatus,
        UUID tenantAppId,
        long tenantManagerRoleCount) {}
