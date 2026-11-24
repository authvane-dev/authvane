package com.authvane.core.mapper;

import com.authvane.core.dto.AppManagerResponse;
import com.authvane.core.dto.CreateAppManagerRequest;
import com.authvane.core.dto.InviteAppManagerRequest;
import com.authvane.core.dto.UpdateAppManagerRequest;
import com.authvane.core.model.AppManager;
import com.authvane.core.model.AppManagerStatus;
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
