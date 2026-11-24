package com.brehon.core.service;

import com.brehon.core.dto.PermissionSyncRequest;
import com.brehon.core.dto.PermissionSyncResponse;
import java.util.UUID;

public interface PermissionSyncService {
    public PermissionSyncResponse syncPermissions(
            UUID appId, UUID clientId, PermissionSyncRequest request);
}
