package dev.authvane.core.dto;

import dev.authvane.core.model.UserStatus;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserResponse {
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
    private Set<RoleResponse> roles;
    private Instant createdAt;
    private Instant updatedAt;
    private String createdBy;
    private String updatedBy;
}
