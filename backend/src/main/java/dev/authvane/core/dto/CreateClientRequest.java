package dev.authvane.core.dto;

import dev.authvane.core.model.ClientType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CreateClientRequest {

    @NotBlank
    @Size(max = 150)
    private String name;

    @NotNull private ClientType clientType;

    private List<@ValidOrigin String> allowedOrigins;

    @Size(max = 20)
    private List<@ValidRedirectUri String> allowedRedirectUris;

    public CreateClientRequest(String name, ClientType clientType, List<String> allowedOrigins) {
        this.name = name;
        this.clientType = clientType;
        this.allowedOrigins = allowedOrigins;
    }
}
