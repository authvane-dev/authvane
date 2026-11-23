package com.company.brehon.dto;

import com.company.brehon.model.ClientType;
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
}
