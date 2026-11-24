package com.authvane.core.service;

import com.authvane.core.dto.CreatePermissionRequest;
import com.authvane.core.dto.PagedResponse;
import com.authvane.core.dto.PermissionResponse;
import com.authvane.core.dto.UpdatePermissionRequest;
import com.authvane.core.model.PermissionSource;
import com.authvane.core.model.PermissionStatus;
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
