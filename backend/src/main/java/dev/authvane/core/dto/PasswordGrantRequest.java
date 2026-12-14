package dev.authvane.core.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "Password grant request")
public record PasswordGrantRequest(
        String clientId,
        @NotBlank(message = "Email is required") @Email(message = "Invalid email format")
                String email,
        @NotBlank(message = "Password is required") @Size(max = 128) String password,
        @Size(max = 2048) String turnstileToken,
        String scope,
        @Size(max = 200) String nonce)
        implements TokenRequest {

    public PasswordGrantRequest(String clientId, String email, String password) {
        this(clientId, email, password, null, null, null);
    }

    public PasswordGrantRequest(
            String clientId, String email, String password, String turnstileToken) {
        this(clientId, email, password, turnstileToken, null, null);
    }
}
