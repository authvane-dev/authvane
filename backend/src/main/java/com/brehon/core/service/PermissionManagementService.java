package com.brehon.core.service;

import com.brehon.core.dto.CreatePermissionRequest;
import com.brehon.core.dto.PagedResponse;
import com.brehon.core.dto.PermissionResponse;
import com.brehon.core.dto.UpdatePermissionRequest;
import com.brehon.core.model.PermissionSource;
import com.brehon.core.model.PermissionStatus;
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
