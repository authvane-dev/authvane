package dev.authvane.core.service;

import dev.authvane.core.dto.CreatePermissionRequest;
import dev.authvane.core.dto.PagedResponse;
import dev.authvane.core.dto.PermissionResponse;
import dev.authvane.core.dto.UpdatePermissionRequest;
import dev.authvane.core.model.PermissionSource;
import dev.authvane.core.model.PermissionStatus;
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
