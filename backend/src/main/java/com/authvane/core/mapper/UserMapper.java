package com.authvane.core.mapper;

import com.authvane.core.dto.CreateUserRequest;
import com.authvane.core.dto.InviteUserRequest;
import com.authvane.core.dto.RoleResponse;
import com.authvane.core.dto.UpdateUserRequest;
import com.authvane.core.dto.UserResponse;
import com.authvane.core.model.App;
import com.authvane.core.model.Tenant;
import com.authvane.core.model.User;
import com.authvane.core.model.UserStatus;
import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

@Service
public class UserMapper implements BaseMapper<User, UserResponse> {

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
        user.setMetadata(
                request.getMetadata() != null
                        ? new HashMap<>(request.getMetadata())
                        : new HashMap<>());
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

    @Override
    public User toEntity(UserResponse response) {
        if (response == null) {
            return null;
        }
        User user = new User();
        user.setId(response.getId());
        user.setEmail(response.getEmail());
        user.setFirstName(response.getFirstName());
        user.setLastName(response.getLastName());
        user.setStatus(response.getStatus());
        user.setEmailVerifiedAt(response.getEmailVerifiedAt());
        user.setMetadata(
                response.getMetadata() != null
                        ? new HashMap<>(response.getMetadata())
                        : new HashMap<>());
        user.setCreatedAt(response.getCreatedAt());
        user.setUpdatedAt(response.getUpdatedAt());
        user.setCreatedBy(response.getCreatedBy());
        user.setUpdatedBy(response.getUpdatedBy());
        return user;
    }

    @Override
    public UserResponse toDTO(User user) {
        if (user == null) {
            return null;
        }
        Set<RoleResponse> roles =
                user.getUserRoles() != null
                        ? user.getUserRoles().stream()
                                .filter(ur -> ur.getRole() != null)
                                .map(ur -> roleMapper.toResponse(ur.getRole()))
                                .collect(Collectors.toSet())
                        : new HashSet<>();

        Instant activeLockedUntil =
                user.getLockedUntil() != null && user.getLockedUntil().isAfter(Instant.now())
                        ? user.getLockedUntil()
                        : null;

        return UserResponse.builder()
                .id(user.getId())
                .appId(user.getApp() != null ? user.getApp().getId() : null)
                .tenantId(user.getTenant() != null ? user.getTenant().getId() : null)
                .email(user.getEmail())
                .firstName(user.getFirstName())
                .lastName(user.getLastName())
                .status(user.getStatus())
                .emailVerifiedAt(user.getEmailVerifiedAt())
                .lockedUntil(activeLockedUntil)
                .metadata(user.getMetadata())
                .roles(roles)
                .createdAt(user.getCreatedAt())
                .updatedAt(user.getUpdatedAt())
                .createdBy(user.getCreatedBy())
                .updatedBy(user.getUpdatedBy())
                .build();
    }

    @Override
    public UserResponse toResponse(User user) {
        return toDTO(user);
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
