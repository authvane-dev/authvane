package com.company.uaa.dto.client;

import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ClientSecretResponse {
    private UUID id;
    private String clientId;
    private String clientSecret;
    private String name;
}
