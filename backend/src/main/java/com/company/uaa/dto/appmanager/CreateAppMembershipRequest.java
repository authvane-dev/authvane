package com.company.uaa.dto.appmanager;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CreateAppMembershipRequest {

    @NotNull
    private UUID appId;

    @NotNull
    private UUID appManagerId;
}
