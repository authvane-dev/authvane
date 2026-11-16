package com.company.uaa.mapper;

import com.company.uaa.dto.permission.PermissionResponse;
import com.company.uaa.dto.roletemplate.CreateRoleTemplateRequest;
import com.company.uaa.dto.roletemplate.RoleTemplateResponse;
import com.company.uaa.dto.roletemplate.UpdateRoleTemplateRequest;
import com.company.uaa.model.entity.App;
import com.company.uaa.model.entity.RoleTemplate;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;

@Component
public class RoleTemplateMapper {

    private final PermissionMapper permissionMapper;

    public RoleTemplateMapper(PermissionMapper permissionMapper) {
        this.permissionMapper = permissionMapper;
    }

    public RoleTemplate toEntity(CreateRoleTemplateRequest request, App app) {
        if (request == null) {
            return null;
        }
        RoleTemplate template = new RoleTemplate();
        template.setApp(app);
        template.setName(request.getName());
        template.setDescription(request.getDescription());
        return template;
    }

    public RoleTemplateResponse toResponse(RoleTemplate template) {
        if (template == null) {
            return null;
        }
        Set<PermissionResponse> permissions = template.getPermissions() != null
                ? template.getPermissions().stream()
                .filter(rtp -> rtp.getPermission() != null)
                .map(rtp -> permissionMapper.toResponse(rtp.getPermission()))
                .collect(Collectors.toSet())
                : new HashSet<>();

        return RoleTemplateResponse.builder()
                .id(template.getId())
                .appId(template.getApp() != null ? template.getApp().getId() : null)
                .name(template.getName())
                .description(template.getDescription())
                .permissions(permissions)
                .createdAt(template.getCreatedAt())
                .updatedAt(template.getUpdatedAt())
                .createdBy(template.getCreatedBy())
                .updatedBy(template.getUpdatedBy())
                .build();
    }

    public void updateEntity(RoleTemplate template, UpdateRoleTemplateRequest request) {
        if (template == null || request == null) {
            return;
        }
        if (request.getName() != null) {
            template.setName(request.getName());
        }
        if (request.getDescription() != null) {
            template.setDescription(request.getDescription());
        }
    }
}
