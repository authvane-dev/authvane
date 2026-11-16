package com.company.uaa.dto.permission;

import com.company.uaa.model.enums.PermissionStatus;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UpdatePermissionRequest {

    @Size(max = 100)
    private String groupName;

    @Size(max = 255)
    private String description;

    private List<EndpointDefinitionDto> endpoints;

    private PermissionStatus status;
}
