package com.company.uaa.dto.client;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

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
