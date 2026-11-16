package com.company.uaa.dto.appmanager;

import com.company.uaa.model.enums.AppMembershipStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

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
