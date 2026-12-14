package dev.authvane.core.service.impl;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import dev.authvane.core.model.Client;
import dev.authvane.core.model.ClientStatus;
import dev.authvane.core.model.ClientType;
import dev.authvane.core.repository.ClientRepository;
import dev.authvane.core.service.AllowedOriginsCacheService;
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
