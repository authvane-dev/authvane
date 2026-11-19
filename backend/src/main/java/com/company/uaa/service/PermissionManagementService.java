package com.company.uaa.service;

import com.company.uaa.dto.CreatePermissionRequest;
import com.company.uaa.dto.PagedResponse;
import com.company.uaa.dto.PermissionResponse;
import com.company.uaa.dto.UpdatePermissionRequest;
import com.company.uaa.model.PermissionSource;
import com.company.uaa.model.PermissionStatus;
import java.util.UUID;
import org.springframework.data.domain.Pageable;

public interface PermissionManagementService {
    public PagedResponse<PermissionResponse> listPermissions(
            UUID appId,
            UUID managerId,
            String group,
            PermissionStatus status,
            PermissionSource source,
            Pageable pageable);

    public PagedResponse<PermissionResponse> listActivePermissions(UUID appId, Pageable pageable);

    public PermissionResponse createPermission(
            UUID appId, UUID managerId, CreatePermissionRequest request);

    public PermissionResponse updatePermission(
            UUID appId, UUID managerId, UUID permissionId, UpdatePermissionRequest request);

    public void deletePermission(UUID appId, UUID managerId, UUID permissionId);
}
