package com.company.uaa.dto.app;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CreateAppRequest {

    @NotBlank
    @Size(min = 2, max = 100)
    @Pattern(
            regexp = "^[a-z0-9-]+$",
            message = "Slug must contain only lowercase alphanumeric characters and hyphens")
    private String slug;

    @NotBlank
    @Size(max = 150)
    private String name;

    private String description;

    @Size(max = 500)
    private String emailLinkBaseUrl;
}
