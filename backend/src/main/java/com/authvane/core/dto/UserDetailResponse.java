package com.authvane.core.dto;

import com.authvane.core.model.User;
import com.authvane.core.model.UserStatus;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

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
    private Instant lockedUntil;
    private boolean mfaEnabled;
    private Map<String, Object> metadata;
    private Instant createdAt;
    private Instant updatedAt;
    private List<RoleSummary> roles;

    public static UserDetailResponse from(User user, List<RoleSummary> roles, Instant now) {
        return from(user, roles, now, false);
    }

    public static UserDetailResponse from(
            User user, List<RoleSummary> roles, Instant now, boolean mfaEnabled) {
        Instant activeLockedUntil =
                user.getLockedUntil() != null && user.getLockedUntil().isAfter(now)
                        ? user.getLockedUntil()
                        : null;
        return UserDetailResponse.builder()
                .id(user.getId())
                .appId(user.getApp() != null ? user.getApp().getId() : null)
                .tenantId(user.getTenant() != null ? user.getTenant().getId() : null)
                .email(user.getEmail())
                .firstName(user.getFirstName())
                .lastName(user.getLastName())
                .status(user.getStatus())
                .emailVerifiedAt(user.getEmailVerifiedAt())
                .lockedUntil(activeLockedUntil)
                .mfaEnabled(mfaEnabled)
                .metadata(user.getMetadata())
                .createdAt(user.getCreatedAt())
                .updatedAt(user.getUpdatedAt())
                .roles(roles != null ? roles : List.of())
                .build();
    }
}
