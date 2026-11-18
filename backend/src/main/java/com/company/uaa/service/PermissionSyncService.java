package com.company.uaa.service;

import com.company.uaa.dto.PermissionSyncRequest;
import com.company.uaa.dto.PermissionSyncResponse;
import java.util.UUID;

public interface PermissionSyncService {
    public PermissionSyncResponse syncPermissions(
            UUID appId, UUID clientId, PermissionSyncRequest request);
}
