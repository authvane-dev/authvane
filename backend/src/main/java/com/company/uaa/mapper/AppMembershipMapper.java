package com.company.uaa.mapper;

import com.company.uaa.dto.appmanager.AppMembershipResponse;
import com.company.uaa.model.entity.AppMembership;
import org.springframework.stereotype.Service;

@Service
public class AppMembershipMapper implements BaseMapper<AppMembership, AppMembershipResponse> {

    @Override
    public AppMembership toEntity(AppMembershipResponse response) {
        if (response == null) {
            return null;
        }
        AppMembership membership = new AppMembership();
        membership.setId(response.getId());
        membership.setPrimaryOwner(response.isPrimaryOwner());
        membership.setStatus(response.getStatus());
        membership.setCreatedAt(response.getCreatedAt());
        membership.setUpdatedAt(response.getUpdatedAt());
        membership.setCreatedBy(response.getCreatedBy());
        membership.setUpdatedBy(response.getUpdatedBy());
        return membership;
    }

    @Override
    public AppMembershipResponse toDTO(AppMembership membership) {
        if (membership == null) {
            return null;
        }
        return AppMembershipResponse.builder()
                .id(membership.getId())
                .appId(membership.getApp() != null ? membership.getApp().getId() : null)
                .appName(membership.getApp() != null ? membership.getApp().getName() : null)
                .appManagerId(
                        membership.getAppManager() != null
                                ? membership.getAppManager().getId()
                                : null)
                .appManagerEmail(
                        membership.getAppManager() != null
                                ? membership.getAppManager().getEmail()
                                : null)
                .primaryOwner(membership.isPrimaryOwner())
                .status(membership.getStatus())
                .invitedBy(
                        membership.getInvitedBy() != null
                                ? membership.getInvitedBy().getId()
                                : null)
                .createdAt(membership.getCreatedAt())
                .updatedAt(membership.getUpdatedAt())
                .createdBy(membership.getCreatedBy())
                .updatedBy(membership.getUpdatedBy())
                .build();
    }

    @Override
    public AppMembershipResponse toResponse(AppMembership membership) {
        return toDTO(membership);
    }
}
