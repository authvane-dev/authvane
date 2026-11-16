package com.company.uaa.mapper;

import com.company.uaa.dto.client.ClientResponse;
import com.company.uaa.dto.client.ClientSecretResponse;
import com.company.uaa.dto.client.CreateClientRequest;
import com.company.uaa.dto.client.UpdateClientRequest;
import com.company.uaa.model.entity.App;
import com.company.uaa.model.entity.Client;
import com.company.uaa.model.enums.ClientStatus;
import org.springframework.stereotype.Component;

import java.util.ArrayList;

@Component
public class ClientMapper {

    public Client toEntity(CreateClientRequest request, App app, String clientId, String clientSecretHash) {
        if (request == null) {
            return null;
        }
        Client client = new Client();
        client.setApp(app);
        client.setClientId(clientId);
        client.setClientSecretHash(clientSecretHash);
        client.setName(request.getName());
        client.setClientType(request.getClientType());
        client.setAllowedOrigins(request.getAllowedOrigins() != null ? new ArrayList<>(request.getAllowedOrigins()) : new ArrayList<>());
        client.setBuiltIn(false);
        client.setStatus(ClientStatus.ACTIVE);
        return client;
    }

    public ClientResponse toResponse(Client client) {
        if (client == null) {
            return null;
        }
        return ClientResponse.builder()
                .id(client.getId())
                .appId(client.getApp() != null ? client.getApp().getId() : null)
                .clientId(client.getClientId())
                .name(client.getName())
                .clientType(client.getClientType())
                .allowedOrigins(client.getAllowedOrigins())
                .builtIn(client.isBuiltIn())
                .status(client.getStatus())
                .createdAt(client.getCreatedAt())
                .updatedAt(client.getUpdatedAt())
                .createdBy(client.getCreatedBy())
                .updatedBy(client.getUpdatedBy())
                .build();
    }

    public ClientSecretResponse toSecretResponse(Client client, String rawSecret) {
        if (client == null) {
            return null;
        }
        return ClientSecretResponse.builder()
                .id(client.getId())
                .clientId(client.getClientId())
                .clientSecret(rawSecret)
                .name(client.getName())
                .build();
    }

    public void updateEntity(Client client, UpdateClientRequest request) {
        if (client == null || request == null) {
            return;
        }
        if (request.getName() != null) {
            client.setName(request.getName());
        }
        if (request.getAllowedOrigins() != null) {
            client.setAllowedOrigins(new ArrayList<>(request.getAllowedOrigins()));
        }
        if (request.getStatus() != null) {
            client.setStatus(request.getStatus());
        }
    }
}
