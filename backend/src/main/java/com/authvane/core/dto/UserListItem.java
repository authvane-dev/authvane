package com.authvane.core.dto;

import com.authvane.core.model.User;
import com.authvane.core.model.UserStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserListItem {
    private UUID id;
    private String email;
    private String firstName;
    private String lastName;
    private UserStatus status;
    private Instant emailVerifiedAt;
    private Instant lockedUntil;
    private Instant createdAt;
    private List<RoleSummary> roles;

    public static UserListItem from(User user, List<RoleSummary> roles, Instant now) {
        Instant activeLockedUntil =
                user.getLockedUntil() != null && user.getLockedUntil().isAfter(now)
                        ? user.getLockedUntil()
                        : null;
        return UserListItem.builder()
                .id(user.getId())
                .email(user.getEmail())
                .firstName(user.getFirstName())
                .lastName(user.getLastName())
                .status(user.getStatus())
                .emailVerifiedAt(user.getEmailVerifiedAt())
                .lockedUntil(activeLockedUntil)
                .createdAt(user.getCreatedAt())
                .roles(roles != null ? roles : List.of())
                .build();
    }
}
