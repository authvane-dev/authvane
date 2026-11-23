package com.company.brehon.service;

import com.company.brehon.dto.RolePermissionsResponse;
import java.util.Collection;
import java.util.UUID;

public interface RolePermissionResolverService {
    public RolePermissionsResponse resolve(UUID appId, Collection<UUID> roleIds);
}
