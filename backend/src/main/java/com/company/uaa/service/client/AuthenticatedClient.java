package com.company.uaa.service.client;

import com.company.uaa.model.enums.ClientType;

import java.util.UUID;

public record AuthenticatedClient(
        UUID id,
        String clientId,
        ClientType clientType,
        UUID appId
) {
}
