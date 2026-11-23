package com.company.brehon.dto;

import com.company.brehon.model.AppMembershipStatus;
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
public class AppMembershipResponse {
    private UUID id;
    private UUID appId;
    private String appName;
    private UUID appManagerId;
    private String appManagerEmail;
    private boolean primaryOwner;
    private AppMembershipStatus status;
    private UUID invitedBy;
    private Instant createdAt;
    private Instant updatedAt;
    private String createdBy;
    private String updatedBy;
}
