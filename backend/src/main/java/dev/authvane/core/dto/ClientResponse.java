package dev.authvane.core.dto;

import dev.authvane.core.model.ClientStatus;
import dev.authvane.core.model.ClientType;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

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
    private List<String> allowedRedirectUris;
    private boolean builtIn;
    private ClientStatus status;
    private Instant createdAt;
    private Instant updatedAt;
    private String createdBy;
    private String updatedBy;
}
