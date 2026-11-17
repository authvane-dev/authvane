package com.company.uaa.service.user;

import com.company.uaa.dto.common.PagedResponse;
import com.company.uaa.dto.user.InviteUserRequest;
import com.company.uaa.dto.user.UpdateUserRequest;
import com.company.uaa.dto.user.UserDetailResponse;
import com.company.uaa.dto.user.UserListItem;
import com.company.uaa.model.entity.User;
import com.company.uaa.service.access.TenantAccessLevel;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface UserManagementService {
    public PagedResponse<UserListItem> listUsers(UUID appId, UUID tenantId, String query, Pageable pageable);
    public UserDetailResponse getUser(UUID appId, UUID tenantId, UUID userId);
    public UserDetailResponse inviteUser(UUID appId, UUID tenantId, InviteUserRequest request);
    public UserDetailResponse updateUser(UUID appId, UUID tenantId, UUID userId, UpdateUserRequest request);
    public void resendInvitation(UUID appId, UUID tenantId, UUID userId);
    public void disableUser(UUID appId, UUID tenantId, UUID userId, TenantAccessLevel accessLevel);
    public void enableUser(UUID appId, UUID tenantId, UUID userId);
    public void deleteUser(UUID appId, UUID tenantId, UUID userId, TenantAccessLevel accessLevel);
}
