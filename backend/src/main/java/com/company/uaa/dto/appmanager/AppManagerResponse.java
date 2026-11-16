package com.company.uaa.dto.appmanager;

import com.company.uaa.model.enums.AppManagerStatus;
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
public class AppManagerResponse {
    private UUID id;
    private String email;
    private String firstName;
    private String lastName;
    private AppManagerStatus status;
    private Instant emailVerifiedAt;
    private Instant createdAt;
    private Instant updatedAt;
    private String createdBy;
    private String updatedBy;
}
