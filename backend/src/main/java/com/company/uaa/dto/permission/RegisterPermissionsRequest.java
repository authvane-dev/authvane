package com.company.uaa.dto.permission;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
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
public class RegisterPermissionsRequest {

    @NotEmpty
    private List<@Valid PermissionRegistrationItem> permissions;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class PermissionRegistrationItem {
        @NotBlank
        @Size(max = 150)
        private String name;

        @NotBlank
        @Size(max = 100)
        private String groupName;

        @Size(max = 255)
        private String description;

        private List<EndpointDefinitionDto> endpoints;
    }
}
