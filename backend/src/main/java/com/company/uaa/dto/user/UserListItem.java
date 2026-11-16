package com.company.uaa.dto.user;

import com.company.uaa.model.entity.User;
import com.company.uaa.model.enums.UserStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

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
    private Instant createdAt;
    private List<RoleSummary> roles;

    public static UserListItem from(User user, List<RoleSummary> roles) {
        return UserListItem.builder()
                .id(user.getId())
                .email(user.getEmail())
                .firstName(user.getFirstName())
                .lastName(user.getLastName())
                .status(user.getStatus())
                .emailVerifiedAt(user.getEmailVerifiedAt())
                .createdAt(user.getCreatedAt())
                .roles(roles != null ? roles : List.of())
                .build();
    }
}
