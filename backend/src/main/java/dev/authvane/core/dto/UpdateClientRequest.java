package dev.authvane.core.dto;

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
public class UpdateClientRequest {

    @Size(max = 150)
    private String name;

    private List<@ValidOrigin String> allowedOrigins;

    @Size(max = 20)
    private List<@ValidRedirectUri String> allowedRedirectUris;
}
