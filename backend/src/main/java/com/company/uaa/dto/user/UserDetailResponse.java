package com.company.uaa.dto.user;

import com.company.uaa.model.entity.User;
import com.company.uaa.model.enums.UserStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserDetailResponse {
    private UUID id;
    private UUID appId;
    private UUID tenantId;
    private String email;
    private String firstName;
    private String lastName;
    private UserStatus status;
    private Instant emailVerifiedAt;
    private Map<String, Object> metadata;
    private Instant createdAt;
    private Instant updatedAt;
    private List<RoleSummary> roles;

    public static UserDetailResponse from(User user, List<RoleSummary> roles) {
        return UserDetailResponse.builder()
                .id(user.getId())
                .appId(user.getApp() != null ? user.getApp().getId() : null)
                .tenantId(user.getTenant() != null ? user.getTenant().getId() : null)
                .email(user.getEmail())
                .firstName(user.getFirstName())
                .lastName(user.getLastName())
                .status(user.getStatus())
                .emailVerifiedAt(user.getEmailVerifiedAt())
                .metadata(user.getMetadata())
                .createdAt(user.getCreatedAt())
                .updatedAt(user.getUpdatedAt())
                .roles(roles != null ? roles : List.of())
                .build();
    }
}
