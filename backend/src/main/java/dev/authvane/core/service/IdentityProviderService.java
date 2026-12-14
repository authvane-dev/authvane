package dev.authvane.core.service;

import dev.authvane.core.dto.CreateIdentityProviderRequest;
import dev.authvane.core.dto.IdentityProviderDiscoveryRequest;
import dev.authvane.core.dto.IdentityProviderDiscoveryResponse;
import dev.authvane.core.dto.IdentityProviderResponse;
import dev.authvane.core.dto.PagedResponse;
import dev.authvane.core.dto.UpdateIdentityProviderRequest;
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
