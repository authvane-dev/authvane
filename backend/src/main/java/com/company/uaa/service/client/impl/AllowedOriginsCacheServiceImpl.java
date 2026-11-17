package com.company.uaa.service.client.impl;

import com.company.uaa.model.entity.Client;
import com.company.uaa.model.enums.ClientStatus;
import com.company.uaa.model.enums.ClientType;
import com.company.uaa.repository.ClientRepository;
import com.company.uaa.service.client.AllowedOriginsCacheService;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import java.time.Duration;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AllowedOriginsCacheServiceImpl implements AllowedOriginsCacheService {

    private final ClientRepository clientRepository;

    private final Cache<UUID, Set<String>> cache =
            Caffeine.newBuilder()
                    .expireAfterWrite(Duration.ofSeconds(60))
                    .maximumSize(1000)
                    .build();

    public Set<String> getAllowedOrigins(UUID appId) {
        if (appId == null) {
            return Set.of();
        }
        return cache.get(appId, this::fetchAllowedOrigins);
    }

    public void evict(UUID appId) {
        if (appId != null) {
            cache.invalidate(appId);
        }
    }

    private Set<String> fetchAllowedOrigins(UUID appId) {
        List<Client> clients =
                clientRepository.findByAppIdAndClientTypeAndStatus(
                        appId, ClientType.PUBLIC, ClientStatus.ACTIVE);
        Set<String> origins = new HashSet<>();
        for (Client c : clients) {
            if (c.getAllowedOrigins() != null) {
                origins.addAll(c.getAllowedOrigins());
            }
        }
        return Collections.unmodifiableSet(origins);
    }
}
