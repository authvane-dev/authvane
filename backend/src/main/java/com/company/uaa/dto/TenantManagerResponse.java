package com.company.uaa.dto.tenant;

import com.company.uaa.model.enums.UserStatus;
import java.time.Instant;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TenantManagerResponse {

    private UUID userId;
    private String email;
    private String firstName;
    private String lastName;
    private UserStatus status;
    private Instant assignedAt;
}
