package com.company.uaa.service.client;

import java.util.Set;
import java.util.UUID;

public interface AllowedOriginsCacheService {
    public Set<String> getAllowedOrigins(UUID appId);

    public void evict(UUID appId);
}
