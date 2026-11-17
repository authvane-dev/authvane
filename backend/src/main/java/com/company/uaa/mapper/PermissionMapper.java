package com.company.uaa.mapper;

import com.company.uaa.dto.permission.CreatePermissionRequest;
import com.company.uaa.dto.permission.PermissionResponse;
import com.company.uaa.dto.permission.UpdatePermissionRequest;
import com.company.uaa.model.core.EndpointDefinition;
import com.company.uaa.model.entity.App;
import com.company.uaa.model.entity.Client;
import com.company.uaa.model.entity.Permission;
import com.company.uaa.model.enums.PermissionSource;
import com.company.uaa.model.enums.PermissionStatus;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class PermissionMapper implements BaseMapper<Permission, PermissionResponse> {

    public Permission toEntity(CreatePermissionRequest request, App app) {
        if (request == null) {
            return null;
        }
        Permission permission = new Permission();
        permission.setApp(app);
        permission.setName(request.getName());
        permission.setGroupName(request.getGroupName());
        permission.setDescription(request.getDescription());
        permission.setEndpoints(
                request.getEndpoints() != null
                        ? new ArrayList<>(request.getEndpoints())
                        : new ArrayList<>());
        permission.setSource(PermissionSource.MANUAL);
        permission.setStatus(PermissionStatus.ACTIVE);
        return permission;
    }

    public Permission toEntity(
            String name,
            String groupName,
            String description,
            List<EndpointDefinition> endpoints,
            App app,
            Client client) {
        Permission permission = new Permission();
        permission.setApp(app);
        permission.setName(name);
        permission.setGroupName(groupName);
        permission.setDescription(description);
        permission.setEndpoints(endpoints != null ? new ArrayList<>(endpoints) : new ArrayList<>());
        permission.setSource(PermissionSource.CODE);
        permission.setRegisteredByClient(client);
        permission.setStatus(PermissionStatus.ACTIVE);
        return permission;
    }

    @Override
    public Permission toEntity(PermissionResponse response) {
        if (response == null) {
            return null;
        }
        Permission permission = new Permission();
        permission.setId(response.getId());
        permission.setName(response.getName());
        permission.setGroupName(response.getGroupName());
        permission.setDescription(response.getDescription());
        permission.setEndpoints(
                response.getEndpoints() != null
                        ? new ArrayList<>(response.getEndpoints())
                        : new ArrayList<>());
        permission.setSource(response.getSource());
        permission.setStatus(response.getStatus());
        permission.setCreatedAt(response.getCreatedAt());
        permission.setUpdatedAt(response.getUpdatedAt());
        return permission;
    }

    @Override
    public PermissionResponse toDTO(Permission permission) {
        if (permission == null) {
            return null;
        }
        return PermissionResponse.builder()
                .id(permission.getId())
                .appId(permission.getApp() != null ? permission.getApp().getId() : null)
                .name(permission.getName())
                .groupName(permission.getGroupName())
                .description(permission.getDescription())
                .endpoints(
                        permission.getEndpoints() != null
                                ? new ArrayList<>(permission.getEndpoints())
                                : new ArrayList<>())
                .source(permission.getSource())
                .registeredByClientId(
                        permission.getRegisteredByClient() != null
                                ? permission.getRegisteredByClient().getId()
                                : null)
                .status(permission.getStatus())
                .createdAt(permission.getCreatedAt())
                .updatedAt(permission.getUpdatedAt())
                .build();
    }

    @Override
    public PermissionResponse toResponse(Permission permission) {
        return toDTO(permission);
    }

    public void updateEntity(Permission permission, UpdatePermissionRequest request) {
        if (permission == null || request == null) {
            return;
        }
        if (request.getGroupName() != null) {
            permission.setGroupName(request.getGroupName());
        }
        if (request.getDescription() != null) {
            permission.setDescription(request.getDescription());
        }
    }
}
