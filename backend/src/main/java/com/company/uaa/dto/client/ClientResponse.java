package com.company.uaa.dto.client;

import com.company.uaa.model.enums.ClientStatus;
import com.company.uaa.model.enums.ClientType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ClientResponse {
    private UUID id;
    private UUID appId;
    private String clientId;
    private String name;
    private ClientType clientType;
    private List<String> allowedOrigins;
    private boolean builtIn;
    private ClientStatus status;
    private Instant createdAt;
    private Instant updatedAt;
    private String createdBy;
    private String updatedBy;
}
