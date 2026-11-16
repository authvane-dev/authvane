package com.company.uaa.mapper;

import com.company.uaa.dto.permission.PermissionResponse;
import com.company.uaa.model.entity.Permission;
import org.springframework.stereotype.Component;

import java.util.ArrayList;

@Component
public class PermissionMapper {

    public Permission toEntity(com.company.uaa.dto.permission.CreatePermissionRequest request, com.company.uaa.model.entity.App app) {
        if (request == null) {
            return null;
        }

        return Permission.builder()
                .app(app)
                .name(request.getName())
                .groupName(request.getGroupName())
                .description(request.getDescription())
                .endpoints(request.getEndpoints() != null ? new ArrayList<>(request.getEndpoints()) : new ArrayList<>())
                .source(com.company.uaa.model.enums.PermissionSource.MANUAL)
                .status(com.company.uaa.model.enums.PermissionStatus.ACTIVE)
                .build();
    }

    public PermissionResponse toResponse(Permission permission) {
        if (permission == null) {
            return null;
        }

        return PermissionResponse.builder()
                .id(permission.getId())
                .appId(permission.getApp() != null ? permission.getApp().getId() : null)
                .name(permission.getName())
                .groupName(permission.getGroupName())
                .description(permission.getDescription())
                .endpoints(permission.getEndpoints() != null ? new ArrayList<>(permission.getEndpoints()) : new ArrayList<>())
                .source(permission.getSource())
                .registeredByClientId(permission.getRegisteredByClient() != null ? permission.getRegisteredByClient().getId() : null)
                .status(permission.getStatus())
                .createdAt(permission.getCreatedAt())
                .updatedAt(permission.getUpdatedAt())
                .build();
    }
}
