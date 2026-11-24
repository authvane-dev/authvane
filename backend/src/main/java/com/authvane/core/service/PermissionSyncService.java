package com.authvane.core.service;

import com.authvane.core.dto.PermissionSyncRequest;
import com.authvane.core.dto.PermissionSyncResponse;
import java.util.UUID;

public interface PermissionSyncService {
    public PermissionSyncResponse syncPermissions(
            UUID appId, UUID clientId, PermissionSyncRequest request);
}
