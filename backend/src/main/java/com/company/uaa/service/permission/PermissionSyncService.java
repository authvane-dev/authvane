package com.company.uaa.service.permission;

import com.company.uaa.dto.service.PermissionSyncRequest;
import com.company.uaa.dto.service.PermissionSyncResponse;
import java.util.UUID;

public interface PermissionSyncService {
    public PermissionSyncResponse syncPermissions(
            UUID appId, UUID clientId, PermissionSyncRequest request);
}
