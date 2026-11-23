package com.company.brehon.dto;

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
