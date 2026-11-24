package com.authvane.core.service.impl;

import com.authvane.core.model.AppStatus;
import com.authvane.core.repository.AppRepository;
import com.authvane.core.service.AppIssuerStatusService;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AppIssuerStatusServiceImpl implements AppIssuerStatusService {

    private final AppRepository appRepository;

    private final Cache<String, Boolean> statusCache =
            Caffeine.newBuilder()
                    .expireAfterWrite(Duration.ofSeconds(30))
                    .maximumSize(10_000)
                    .build();

    @Transactional(readOnly = true)
    public boolean isActive(String appSlug) {
        return statusCache.get(
                appSlug,
                slug ->
                        appRepository
                                .findBySlug(slug)
                                .map(app -> app.getStatus() == AppStatus.ACTIVE)
                                .orElse(false));
    }

    public void evict(String appSlug) {
        statusCache.invalidate(appSlug);
    }
}
