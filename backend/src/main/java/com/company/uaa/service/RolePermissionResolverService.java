package com.company.uaa.service;

import com.company.uaa.dto.RolePermissionsResponse;
import java.util.Collection;
import java.util.UUID;

public interface RolePermissionResolverService {
    public RolePermissionsResponse resolve(UUID appId, Collection<UUID> roleIds);
}
