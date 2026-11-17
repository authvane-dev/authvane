package com.company.uaa.service.permission;

import java.util.UUID;

import com.company.uaa.dto.service.PermissionSyncRequest;
import com.company.uaa.dto.service.PermissionSyncResponse;
import com.company.uaa.model.entity.Permission;

public interface PermissionSyncService {
    public PermissionSyncResponse syncPermissions(UUID appId, UUID clientId, PermissionSyncRequest request);
}
