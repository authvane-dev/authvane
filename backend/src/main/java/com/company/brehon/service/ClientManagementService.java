package com.company.brehon.service;

import com.company.brehon.dto.ClientCreatedResponse;
import com.company.brehon.dto.ClientResponse;
import com.company.brehon.dto.ClientSecretResponse;
import com.company.brehon.dto.CreateClientRequest;
import com.company.brehon.dto.PagedResponse;
import com.company.brehon.dto.UpdateClientRequest;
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
