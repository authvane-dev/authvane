package com.brehon.core.service;

import com.brehon.core.dto.RolePermissionsResponse;
import java.util.Collection;
import java.util.UUID;

public interface RolePermissionResolverService {
    public RolePermissionsResponse resolve(UUID appId, Collection<UUID> roleIds);
}
