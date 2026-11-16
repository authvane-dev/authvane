package com.company.uaa.repository.projection;

import java.util.UUID;

public record RolePermissionInfo(UUID roleId, String permissionName) {
}
