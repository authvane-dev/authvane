package com.company.uaa.mapper;

import com.company.uaa.dto.appmanager.AppManagerResponse;
import com.company.uaa.dto.appmanager.CreateAppManagerRequest;
import com.company.uaa.dto.appmanager.InviteAppManagerRequest;
import com.company.uaa.dto.appmanager.UpdateAppManagerRequest;
import com.company.uaa.model.entity.AppManager;
import com.company.uaa.model.enums.AppManagerStatus;
import org.springframework.stereotype.Service;

@Service
public class AppManagerMapper implements BaseMapper<AppManager, AppManagerResponse> {

    public AppManager toEntity(CreateAppManagerRequest request, String passwordHash) {
        if (request == null) {
            return null;
        }
        AppManager manager = new AppManager();
        manager.setEmail(request.getEmail());
        manager.setPasswordHash(passwordHash);
        manager.setFirstName(request.getFirstName());
        manager.setLastName(request.getLastName());
        manager.setStatus(AppManagerStatus.PENDING_VERIFICATION);
        return manager;
    }

    public AppManager toEntity(InviteAppManagerRequest request) {
        if (request == null) {
            return null;
        }
        AppManager manager = new AppManager();
        manager.setEmail(request.getEmail());
        manager.setFirstName(request.getFirstName());
        manager.setLastName(request.getLastName());
        manager.setStatus(AppManagerStatus.INVITED);
        return manager;
    }

    @Override
    public AppManager toEntity(AppManagerResponse response) {
        if (response == null) {
            return null;
        }
        AppManager manager = new AppManager();
        manager.setId(response.getId());
        manager.setEmail(response.getEmail());
        manager.setFirstName(response.getFirstName());
        manager.setLastName(response.getLastName());
        manager.setStatus(response.getStatus());
        manager.setEmailVerifiedAt(response.getEmailVerifiedAt());
        manager.setCreatedAt(response.getCreatedAt());
        manager.setUpdatedAt(response.getUpdatedAt());
        manager.setCreatedBy(response.getCreatedBy());
        manager.setUpdatedBy(response.getUpdatedBy());
        return manager;
    }

    @Override
    public AppManagerResponse toDTO(AppManager manager) {
        if (manager == null) {
            return null;
        }
        return AppManagerResponse.builder()
                .id(manager.getId())
                .email(manager.getEmail())
                .firstName(manager.getFirstName())
                .lastName(manager.getLastName())
                .status(manager.getStatus())
                .emailVerifiedAt(manager.getEmailVerifiedAt())
                .createdAt(manager.getCreatedAt())
                .updatedAt(manager.getUpdatedAt())
                .createdBy(manager.getCreatedBy())
                .updatedBy(manager.getUpdatedBy())
                .build();
    }

    @Override
    public AppManagerResponse toResponse(AppManager manager) {
        return toDTO(manager);
    }

    public void updateEntity(AppManager manager, UpdateAppManagerRequest request) {
        if (manager == null || request == null) {
            return;
        }
        if (request.getFirstName() != null) {
            manager.setFirstName(request.getFirstName());
        }
        if (request.getLastName() != null) {
            manager.setLastName(request.getLastName());
        }
        if (request.getStatus() != null) {
            manager.setStatus(request.getStatus());
        }
    }
}
