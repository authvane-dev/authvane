package com.company.uaa.mapper;

import com.company.uaa.dto.permission.PermissionResponse;
import com.company.uaa.dto.roletemplate.CreateRoleTemplateRequest;
import com.company.uaa.dto.roletemplate.RoleTemplateResponse;
import com.company.uaa.dto.roletemplate.UpdateRoleTemplateRequest;
import com.company.uaa.model.entity.App;
import com.company.uaa.model.entity.RoleTemplate;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

@Service
public class RoleTemplateMapper implements BaseMapper<RoleTemplate, RoleTemplateResponse> {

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

    @Override
    public RoleTemplate toEntity(RoleTemplateResponse response) {
        if (response == null) {
            return null;
        }
        RoleTemplate template = new RoleTemplate();
        template.setId(response.getId());
        template.setName(response.getName());
        template.setDescription(response.getDescription());
        template.setCreatedAt(response.getCreatedAt());
        template.setUpdatedAt(response.getUpdatedAt());
        template.setCreatedBy(response.getCreatedBy());
        template.setUpdatedBy(response.getUpdatedBy());
        return template;
    }

    @Override
    public RoleTemplateResponse toDTO(RoleTemplate template) {
        if (template == null) {
            return null;
        }
        Set<PermissionResponse> permissions =
                template.getPermissions() != null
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

    @Override
    public RoleTemplateResponse toResponse(RoleTemplate template) {
        return toDTO(template);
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
