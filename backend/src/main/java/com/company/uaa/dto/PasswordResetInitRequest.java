package com.company.uaa.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public record PasswordResetInitRequest(
        @NotBlank @Email String email,
        String appSlug
) {}
