package com.authvane.core.service;

import com.authvane.core.dto.CreateIdentityProviderRequest;
import com.authvane.core.dto.IdentityProviderDiscoveryRequest;
import com.authvane.core.dto.IdentityProviderDiscoveryResponse;
import com.authvane.core.dto.IdentityProviderResponse;
import com.authvane.core.dto.PagedResponse;
import com.authvane.core.dto.UpdateIdentityProviderRequest;
import java.util.UUID;
import org.springframework.data.domain.Pageable;

public interface IdentityProviderService {

    PagedResponse<IdentityProviderResponse> listProviders(UUID appId, Pageable pageable);

    IdentityProviderResponse getProvider(UUID appId, UUID providerId);

    IdentityProviderResponse createProvider(
            UUID appId, UUID callerManagerId, CreateIdentityProviderRequest request);

    IdentityProviderResponse updateProvider(
            UUID appId,
            UUID callerManagerId,
            UUID providerId,
            UpdateIdentityProviderRequest request);

    void deleteProvider(UUID appId, UUID callerManagerId, UUID providerId);

    IdentityProviderDiscoveryResponse discover(
            UUID appId, IdentityProviderDiscoveryRequest request);
}
