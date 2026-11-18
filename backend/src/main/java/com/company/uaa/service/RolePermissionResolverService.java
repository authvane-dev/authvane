package com.company.uaa.service.permission;

import com.company.uaa.dto.service.RolePermissionsResponse;
import java.util.Collection;
import java.util.UUID;

public interface RolePermissionResolverService {
    public RolePermissionsResponse resolve(UUID appId, Collection<UUID> roleIds);
}
