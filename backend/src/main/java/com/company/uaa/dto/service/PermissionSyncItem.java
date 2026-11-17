package com.company.uaa.dto.service;

import com.company.uaa.model.core.EndpointDefinition;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.ArrayList;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PermissionSyncItem {

    @NotBlank
    @Size(max = 150)
    @Pattern(
            regexp = "^[a-z0-9:._-]+$",
            message =
                    "Permission name must contain only lowercase alphanumeric characters and ':', '.', '_', '-'")
    private String name;

    @NotBlank
    @Size(max = 100)
    private String group;

    @Size(max = 255)
    private String description;

    @Builder.Default private List<@Valid EndpointDefinition> endpoints = new ArrayList<>();
}
