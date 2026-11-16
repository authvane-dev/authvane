package com.company.uaa.mapper;

import com.company.uaa.dto.role.RoleResponse;
import com.company.uaa.dto.user.CreateUserRequest;
import com.company.uaa.dto.user.InviteUserRequest;
import com.company.uaa.dto.user.UpdateUserRequest;
import com.company.uaa.dto.user.UserResponse;
import com.company.uaa.model.entity.App;
import com.company.uaa.model.entity.Tenant;
import com.company.uaa.model.entity.User;
import com.company.uaa.model.enums.UserStatus;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;

@Component
public class UserMapper {

    private final RoleMapper roleMapper;

    public UserMapper(RoleMapper roleMapper) {
        this.roleMapper = roleMapper;
    }

    public User toEntity(CreateUserRequest request, App app, Tenant tenant, String passwordHash) {
        if (request == null) {
            return null;
        }
        User user = new User();
        user.setApp(app);
        user.setTenant(tenant);
        user.setEmail(request.getEmail());
        user.setPasswordHash(passwordHash);
        user.setFirstName(request.getFirstName());
        user.setLastName(request.getLastName());
        user.setStatus(UserStatus.PENDING_VERIFICATION);
        user.setMetadata(request.getMetadata() != null ? new HashMap<>(request.getMetadata()) : new HashMap<>());
        return user;
    }

    public User toEntity(InviteUserRequest request, App app, Tenant tenant) {
        if (request == null) {
            return null;
        }
        User user = new User();
        user.setApp(app);
        user.setTenant(tenant);
        user.setEmail(request.getEmail());
        user.setFirstName(request.getFirstName());
        user.setLastName(request.getLastName());
        user.setStatus(UserStatus.INVITED);
        user.setMetadata(new HashMap<>());
        return user;
    }

    public UserResponse toResponse(User user) {
        if (user == null) {
            return null;
        }
        Set<RoleResponse> roles = user.getUserRoles() != null
                ? user.getUserRoles().stream()
                .filter(ur -> ur.getRole() != null)
                .map(ur -> roleMapper.toResponse(ur.getRole()))
                .collect(Collectors.toSet())
                : new HashSet<>();

        return UserResponse.builder()
                .id(user.getId())
                .appId(user.getApp() != null ? user.getApp().getId() : null)
                .tenantId(user.getTenant() != null ? user.getTenant().getId() : null)
                .email(user.getEmail())
                .firstName(user.getFirstName())
                .lastName(user.getLastName())
                .status(user.getStatus())
                .emailVerifiedAt(user.getEmailVerifiedAt())
                .metadata(user.getMetadata())
                .roles(roles)
                .createdAt(user.getCreatedAt())
                .updatedAt(user.getUpdatedAt())
                .createdBy(user.getCreatedBy())
                .updatedBy(user.getUpdatedBy())
                .build();
    }

    public void updateEntity(User user, UpdateUserRequest request) {
        if (user == null || request == null) {
            return;
        }
        if (request.getFirstName() != null) {
            user.setFirstName(request.getFirstName());
        }
        if (request.getLastName() != null) {
            user.setLastName(request.getLastName());
        }
        if (request.getStatus() != null) {
            user.setStatus(request.getStatus());
        }
        if (request.getMetadata() != null) {
            user.setMetadata(new HashMap<>(request.getMetadata()));
        }
    }
}
