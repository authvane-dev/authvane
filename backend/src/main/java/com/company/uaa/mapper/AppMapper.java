package com.company.uaa.mapper;

import com.company.uaa.dto.app.AppResponse;
import com.company.uaa.dto.app.CreateAppRequest;
import com.company.uaa.dto.app.UpdateAppRequest;
import com.company.uaa.model.entity.App;
import com.company.uaa.model.enums.AppStatus;
import org.springframework.stereotype.Component;

@Component
public class AppMapper {

    public App toEntity(CreateAppRequest request) {
        if (request == null) {
            return null;
        }
        App app = new App();
        app.setSlug(request.getSlug());
        app.setName(request.getName());
        app.setDescription(request.getDescription());
        app.setEmailLinkBaseUrl(request.getEmailLinkBaseUrl());
        app.setStatus(AppStatus.ACTIVE);
        return app;
    }

    public AppResponse toResponse(App app) {
        if (app == null) {
            return null;
        }
        return AppResponse.builder()
                .id(app.getId())
                .slug(app.getSlug())
                .name(app.getName())
                .description(app.getDescription())
                .emailLinkBaseUrl(app.getEmailLinkBaseUrl())
                .status(app.getStatus())
                .createdAt(app.getCreatedAt())
                .updatedAt(app.getUpdatedAt())
                .createdBy(app.getCreatedBy())
                .updatedBy(app.getUpdatedBy())
                .build();
    }

    public void updateEntity(App app, UpdateAppRequest request) {
        if (app == null || request == null) {
            return;
        }
        if (request.getName() != null) {
            app.setName(request.getName());
        }
        if (request.getDescription() != null) {
            app.setDescription(request.getDescription());
        }
        if (request.getEmailLinkBaseUrl() != null) {
            app.setEmailLinkBaseUrl(request.getEmailLinkBaseUrl());
        }
        if (request.getStatus() != null) {
            app.setStatus(request.getStatus());
        }
    }
}
