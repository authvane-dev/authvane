package com.company.uaa.dto.tenant;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UpdateTenantSettingsRequest {

    private Boolean selfRegistrationEnabled;

    private UUID defaultRoleId;
}
