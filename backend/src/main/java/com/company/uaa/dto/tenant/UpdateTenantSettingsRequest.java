package com.company.uaa.dto.tenant;

import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UpdateTenantSettingsRequest {

    private Boolean selfRegistrationEnabled;

    private UUID defaultRoleId;
}
