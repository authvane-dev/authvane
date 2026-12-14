package dev.authvane.core.service;

import dev.authvane.core.dto.InviteUserRequest;
import dev.authvane.core.dto.PagedResponse;
import dev.authvane.core.dto.UpdateUserRequest;
import dev.authvane.core.dto.UserDetailResponse;
import dev.authvane.core.dto.UserListItem;
import java.util.UUID;
import org.springframework.data.domain.Pageable;

public interface UserManagementService {
    public PagedResponse<UserListItem> listUsers(
            UUID appId, UUID tenantId, String query, Pageable pageable);

    public UserDetailResponse getUser(UUID appId, UUID tenantId, UUID userId);

    public UserDetailResponse inviteUser(UUID appId, UUID tenantId, InviteUserRequest request);

    public UserDetailResponse updateUser(
            UUID appId, UUID tenantId, UUID userId, UpdateUserRequest request);

    public void resendInvitation(UUID appId, UUID tenantId, UUID userId);

    public void disableUser(UUID appId, UUID tenantId, UUID userId, TenantAccessLevel accessLevel);

    public void enableUser(UUID appId, UUID tenantId, UUID userId, TenantAccessLevel accessLevel);

    public void unlockUser(UUID appId, UUID tenantId, UUID userId, TenantAccessLevel accessLevel);

    public void resetUserMfa(UUID appId, UUID tenantId, UUID userId, TenantAccessLevel accessLevel);

    public void deleteUser(UUID appId, UUID tenantId, UUID userId, TenantAccessLevel accessLevel);
}
