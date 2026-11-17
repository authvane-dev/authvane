package com.company.uaa.mapper;

import com.company.uaa.dto.app.AppResponse;
import com.company.uaa.dto.app.CreateAppRequest;
import com.company.uaa.dto.app.UpdateAppRequest;
import com.company.uaa.model.entity.App;
import com.company.uaa.model.enums.AppStatus;
import org.springframework.stereotype.Service;

@Service
public class AppMapper implements BaseMapper<App, AppResponse> {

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

    @Override
    public App toEntity(AppResponse response) {
        if (response == null) {
            return null;
        }
        App app = new App();
        app.setId(response.getId());
        app.setSlug(response.getSlug());
        app.setName(response.getName());
        app.setDescription(response.getDescription());
        app.setEmailLinkBaseUrl(response.getEmailLinkBaseUrl());
        app.setStatus(response.getStatus());
        app.setCreatedAt(response.getCreatedAt());
        app.setUpdatedAt(response.getUpdatedAt());
        app.setCreatedBy(response.getCreatedBy());
        app.setUpdatedBy(response.getUpdatedBy());
        return app;
    }

    @Override
    public AppResponse toDTO(App app) {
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

    @Override
    public AppResponse toResponse(App app) {
        return toDTO(app);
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
