package com.company.uaa.mapper;

import com.company.uaa.dto.permission.PermissionResponse;
import com.company.uaa.dto.role.CreateRoleRequest;
import com.company.uaa.dto.role.RoleResponse;
import com.company.uaa.dto.role.UpdateRoleRequest;
import com.company.uaa.model.entity.App;
import com.company.uaa.model.entity.Role;
import com.company.uaa.model.entity.Tenant;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

@Service
public class RoleMapper implements BaseMapper<Role, RoleResponse> {

    private final PermissionMapper permissionMapper;

    public RoleMapper(PermissionMapper permissionMapper) {
        this.permissionMapper = permissionMapper;
    }

    public Role toEntity(CreateRoleRequest request, App app, Tenant tenant) {
        if (request == null) {
            return null;
        }
        Role role = new Role();
        role.setApp(app);
        role.setTenant(tenant);
        role.setName(request.getName());
        role.setDescription(request.getDescription());
        role.setBuiltIn(false);
        return role;
    }

    @Override
    public Role toEntity(RoleResponse response) {
        if (response == null) {
            return null;
        }
        Role role = new Role();
        role.setId(response.getId());
        role.setName(response.getName());
        role.setDescription(response.getDescription());
        role.setBuiltIn(response.isBuiltIn());
        role.setCreatedAt(response.getCreatedAt());
        role.setUpdatedAt(response.getUpdatedAt());
        role.setCreatedBy(response.getCreatedBy());
        role.setUpdatedBy(response.getUpdatedBy());
        return role;
    }

    @Override
    public RoleResponse toDTO(Role role) {
        if (role == null) {
            return null;
        }
        Set<PermissionResponse> permissions =
                role.getPermissions() != null
                        ? role.getPermissions().stream()
                                .filter(rp -> rp.getPermission() != null)
                                .map(rp -> permissionMapper.toResponse(rp.getPermission()))
                                .collect(Collectors.toSet())
                        : new HashSet<>();

        return RoleResponse.builder()
                .id(role.getId())
                .appId(role.getApp() != null ? role.getApp().getId() : null)
                .tenantId(role.getTenant() != null ? role.getTenant().getId() : null)
                .name(role.getName())
                .description(role.getDescription())
                .builtIn(role.isBuiltIn())
                .permissions(permissions)
                .createdAt(role.getCreatedAt())
                .updatedAt(role.getUpdatedAt())
                .createdBy(role.getCreatedBy())
                .updatedBy(role.getUpdatedBy())
                .build();
    }

    @Override
    public RoleResponse toResponse(Role role) {
        return toDTO(role);
    }

    public void updateEntity(Role role, UpdateRoleRequest request) {
        if (role == null || request == null) {
            return;
        }
        if (request.getName() != null) {
            role.setName(request.getName());
        }
        if (request.getDescription() != null) {
            role.setDescription(request.getDescription());
        }
    }
}
