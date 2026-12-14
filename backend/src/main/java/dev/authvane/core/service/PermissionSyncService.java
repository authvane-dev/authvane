package dev.authvane.core.service;

import dev.authvane.core.dto.PermissionSyncRequest;
import dev.authvane.core.dto.PermissionSyncResponse;
import java.util.UUID;

public interface PermissionSyncService {
    public PermissionSyncResponse syncPermissions(
            UUID appId, UUID clientId, PermissionSyncRequest request);
}
