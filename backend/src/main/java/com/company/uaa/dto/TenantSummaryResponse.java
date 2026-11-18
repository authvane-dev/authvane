package com.company.uaa.dto.tenant;

import com.company.uaa.model.enums.TenantStatus;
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
public class TenantSummaryResponse {
    private UUID id;
    private UUID appId;
    private String slug;
    private String name;
    private TenantStatus status;
    private boolean selfRegistrationEnabled;
    private long userCount;
    private Instant createdAt;
}
