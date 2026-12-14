package dev.authvane.core.dto;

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
public class PlatformLoginRequest {

    @NotBlank @Email private String email;

    @NotBlank
    @Size(max = 128)
    private String password;

    @Size(max = 2048)
    private String turnstileToken;

    public PlatformLoginRequest(String email, String password) {
        this(email, password, null);
    }
}
