package com.company.brehon.repository.projection;

import java.util.UUID;

public record UserRoleAssignmentInfo(
        UUID userId, UUID roleId, String roleName, String roleDescription) {}
