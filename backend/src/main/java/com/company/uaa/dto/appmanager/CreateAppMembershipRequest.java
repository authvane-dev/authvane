package com.company.uaa.dto.appmanager;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CreateAppMembershipRequest {

    @NotNull private UUID appId;

    @NotNull private UUID appManagerId;
}
