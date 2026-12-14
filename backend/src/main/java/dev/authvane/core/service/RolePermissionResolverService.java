package dev.authvane.core.service;

import dev.authvane.core.dto.RolePermissionsResponse;
import java.util.Collection;
import java.util.UUID;

public interface RolePermissionResolverService {
    public RolePermissionsResponse resolve(UUID appId, Collection<UUID> roleIds);
}
