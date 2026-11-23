package com.company.brehon.dto;

import com.company.brehon.model.TenantStatus;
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
public class TenantResponse {
    private UUID id;
    private UUID appId;
    private String slug;
    private String name;
    private TenantStatus status;
    private boolean selfRegistrationEnabled;
    private UUID defaultRoleId;
    private String defaultRoleName;
    private long userCount;
    private Instant createdAt;
    private Instant updatedAt;
    private String createdBy;
    private String updatedBy;
}
