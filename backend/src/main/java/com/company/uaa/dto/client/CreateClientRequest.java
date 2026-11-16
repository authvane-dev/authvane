package com.company.uaa.dto.client;

import com.company.uaa.model.enums.ClientType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CreateClientRequest {

    @NotNull
    private UUID appId;

    @NotBlank
    @Size(max = 150)
    private String name;

    @NotNull
    private ClientType clientType;

    private List<String> allowedOrigins;
}
