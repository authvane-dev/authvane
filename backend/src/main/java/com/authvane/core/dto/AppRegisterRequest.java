package com.authvane.core.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AppRegisterRequest {

    @NotBlank(message = "Client ID is required")
    private String clientId;

    @NotBlank(message = "Tenant slug is required")
    private String tenantSlug;

    @NotBlank(message = "Email is required")
    @Email(message = "Invalid email format")
    private String email;

    @NotBlank(message = "Password is required")
    @ValidPassword
    private String password;

    private String firstName;
    private String lastName;

    @Size(max = 2048)
    private String turnstileToken;
}
