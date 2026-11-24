package com.brehon.core.repository.projection;

import java.util.UUID;

public record UserRoleAssignmentInfo(
        UUID userId, UUID roleId, String roleName, String roleDescription) {}
