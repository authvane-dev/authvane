package com.company.uaa.dto.roletemplate;

import jakarta.validation.constraints.NotNull;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SetPermissionsRequest {

    @NotNull @Builder.Default private List<UUID> permissionIds = new ArrayList<>();
}
