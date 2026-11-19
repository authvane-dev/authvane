package com.company.uaa.service;

import com.company.uaa.dto.ClientCreatedResponse;
import com.company.uaa.dto.ClientResponse;
import com.company.uaa.dto.ClientSecretResponse;
import com.company.uaa.dto.CreateClientRequest;
import com.company.uaa.dto.PagedResponse;
import com.company.uaa.dto.UpdateClientRequest;
import java.util.UUID;
import org.springframework.data.domain.Pageable;

public interface ClientManagementService {
    public PagedResponse<ClientResponse> listClients(UUID appId, Pageable pageable);

    public ClientResponse getClient(UUID appId, String idOrClientId);

    public ClientCreatedResponse createClient(
            UUID appId, UUID callerManagerId, CreateClientRequest request);

    public ClientResponse updateClient(
            UUID appId, UUID callerManagerId, String idOrClientId, UpdateClientRequest request);

    public ClientSecretResponse rotateSecret(UUID appId, UUID callerManagerId, String idOrClientId);

    public void disableClient(UUID appId, UUID callerManagerId, String idOrClientId);

    public void enableClient(UUID appId, UUID callerManagerId, String idOrClientId);

    public void deleteClient(UUID appId, UUID callerManagerId, String idOrClientId);
}
