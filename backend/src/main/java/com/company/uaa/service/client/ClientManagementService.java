package com.company.uaa.service.client;

import com.company.uaa.dto.client.ClientCreatedResponse;
import com.company.uaa.dto.client.ClientResponse;
import com.company.uaa.dto.client.ClientSecretResponse;
import com.company.uaa.dto.client.CreateClientRequest;
import com.company.uaa.dto.client.UpdateClientRequest;

import com.company.uaa.model.entity.Client;
import java.util.List;
import java.util.UUID;

public interface ClientManagementService {
    public List<ClientResponse> listClients(UUID appId);
    public ClientResponse getClient(UUID appId, String idOrClientId);
    public ClientCreatedResponse createClient(UUID appId, UUID callerManagerId, CreateClientRequest request);
    public ClientResponse updateClient(UUID appId, UUID callerManagerId, String idOrClientId, UpdateClientRequest request);
    public ClientSecretResponse rotateSecret(UUID appId, UUID callerManagerId, String idOrClientId);
    public void disableClient(UUID appId, UUID callerManagerId, String idOrClientId);
    public void enableClient(UUID appId, UUID callerManagerId, String idOrClientId);
    public void deleteClient(UUID appId, UUID callerManagerId, String idOrClientId);
}
