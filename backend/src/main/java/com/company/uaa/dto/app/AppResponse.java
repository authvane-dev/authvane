package com.company.uaa.dto.app;

import com.company.uaa.model.enums.AppStatus;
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
public class AppResponse {
    private UUID id;
    private String slug;
    private String name;
    private String description;
    private String emailLinkBaseUrl;
    private String verifyEmailUrl;
    private String resetPasswordUrl;
    private String acceptInvitationUrl;
    private AppStatus status;
    private boolean primaryOwner;
    private Instant createdAt;
    private Instant updatedAt;
    private String createdBy;
    private String updatedBy;
}
