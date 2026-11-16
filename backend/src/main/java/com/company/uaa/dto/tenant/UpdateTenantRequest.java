package com.company.uaa.dto.tenant;

import com.company.uaa.model.enums.TenantStatus;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UpdateTenantRequest {

    @Size(max = 150)
    private String name;

    private TenantStatus status;

    private Boolean selfRegistrationEnabled;

    private UUID defaultRoleId;
}
