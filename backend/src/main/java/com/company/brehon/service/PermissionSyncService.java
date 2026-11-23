package com.company.brehon.service;

import com.company.brehon.dto.PermissionSyncRequest;
import com.company.brehon.dto.PermissionSyncResponse;
import java.util.UUID;

public interface PermissionSyncService {
    public PermissionSyncResponse syncPermissions(
            UUID appId, UUID clientId, PermissionSyncRequest request);
}
