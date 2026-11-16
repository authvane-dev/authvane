package com.company.uaa.mapper;

import com.company.uaa.dto.permission.CreatePermissionRequest;
import com.company.uaa.dto.permission.EndpointDefinitionDto;
import com.company.uaa.dto.permission.PermissionResponse;
import com.company.uaa.dto.permission.UpdatePermissionRequest;
import com.company.uaa.model.core.EndpointDefinition;
import com.company.uaa.model.entity.App;
import com.company.uaa.model.entity.Client;
import com.company.uaa.model.entity.Permission;
import com.company.uaa.model.enums.PermissionSource;
import com.company.uaa.model.enums.PermissionStatus;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
public class PermissionMapper {

    public Permission toEntity(CreatePermissionRequest request, App app) {
        if (request == null) {
            return null;
        }
        Permission permission = new Permission();
        permission.setApp(app);
        permission.setName(request.getName());
        permission.setGroupName(request.getGroupName());
        permission.setDescription(request.getDescription());
        permission.setEndpoints(toEndpointDefinitions(request.getEndpoints()));
        permission.setSource(PermissionSource.MANUAL);
        permission.setStatus(PermissionStatus.ACTIVE);
        return permission;
    }

    public Permission toEntity(String name, String groupName, String description, List<EndpointDefinitionDto> endpoints, App app, Client client) {
        Permission permission = new Permission();
        permission.setApp(app);
        permission.setName(name);
        permission.setGroupName(groupName);
        permission.setDescription(description);
        permission.setEndpoints(toEndpointDefinitions(endpoints));
        permission.setSource(PermissionSource.CODE);
        permission.setRegisteredByClient(client);
        permission.setStatus(PermissionStatus.ACTIVE);
        return permission;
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
                .endpoints(toEndpointDtos(permission.getEndpoints()))
                .source(permission.getSource())
                .registeredByClientId(permission.getRegisteredByClient() != null ? permission.getRegisteredByClient().getId() : null)
                .status(permission.getStatus())
                .createdAt(permission.getCreatedAt())
                .updatedAt(permission.getUpdatedAt())
                .createdBy(permission.getCreatedBy())
                .updatedBy(permission.getUpdatedBy())
                .build();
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
        if (request.getEndpoints() != null) {
            permission.setEndpoints(toEndpointDefinitions(request.getEndpoints()));
        }
        if (request.getStatus() != null) {
            permission.setStatus(request.getStatus());
        }
    }

    public EndpointDefinition toEndpointDefinition(EndpointDefinitionDto dto) {
        if (dto == null) {
            return null;
        }
        return new EndpointDefinition(dto.getMethod(), dto.getPath());
    }

    public EndpointDefinitionDto toEndpointDto(EndpointDefinition definition) {
        if (definition == null) {
            return null;
        }
        return new EndpointDefinitionDto(definition.getMethod(), definition.getPath());
    }

    public List<EndpointDefinition> toEndpointDefinitions(List<EndpointDefinitionDto> dtos) {
        if (dtos == null) {
            return new ArrayList<>();
        }
        return dtos.stream().map(this::toEndpointDefinition).toList();
    }

    public List<EndpointDefinitionDto> toEndpointDtos(List<EndpointDefinition> definitions) {
        if (definitions == null) {
            return new ArrayList<>();
        }
        return definitions.stream().map(this::toEndpointDto).toList();
    }
}
