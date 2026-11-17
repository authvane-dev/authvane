package com.company.uaa.dto.tenant;

import jakarta.validation.constraints.Size;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UpdateTenantRequest {

    @Size(max = 150)
    private String name;

    private Boolean selfRegistrationEnabled;

    private UUID defaultRoleId;
}
