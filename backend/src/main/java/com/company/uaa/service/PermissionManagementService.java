package com.company.uaa.service;

import com.company.uaa.dto.CreatePermissionRequest;
import com.company.uaa.dto.PermissionResponse;
import com.company.uaa.dto.UpdatePermissionRequest;
import com.company.uaa.model.PermissionSource;
import com.company.uaa.model.PermissionStatus;
import java.util.List;
import java.util.UUID;

public interface PermissionManagementService {
    public List<PermissionResponse> listPermissions(
            UUID appId,
            UUID managerId,
            String group,
            PermissionStatus status,
            PermissionSource source);

    public List<PermissionResponse> listActivePermissions(UUID appId);

    public PermissionResponse createPermission(
            UUID appId, UUID managerId, CreatePermissionRequest request);

    public PermissionResponse updatePermission(
            UUID appId, UUID managerId, UUID permissionId, UpdatePermissionRequest request);

    public void deletePermission(UUID appId, UUID managerId, UUID permissionId);
}
