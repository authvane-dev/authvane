package com.company.brehon.dto;

import com.company.brehon.model.AppManagerStatus;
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
