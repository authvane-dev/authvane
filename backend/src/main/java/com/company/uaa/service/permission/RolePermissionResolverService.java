package com.company.uaa.service.permission;

import java.util.Collection;
import java.util.UUID;

import com.company.uaa.dto.service.RolePermissionsResponse;

public interface RolePermissionResolverService {
    public RolePermissionsResponse resolve(UUID appId, Collection<UUID> roleIds);
}
