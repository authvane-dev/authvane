package com.company.uaa.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record CreateAppRequest(
        @NotBlank @Pattern(regexp = "^[a-z0-9-]+$") String slug,
        @NotBlank String name,
        String description,
        String emailLinkBaseUrl
) {}
