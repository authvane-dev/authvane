package dev.authvane.core.service.impl;

import dev.authvane.core.config.AuthvaneProperties;
import dev.authvane.core.service.IssuerUriService;
import dev.authvane.core.service.ReservedNames;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class IssuerUriServiceImpl implements IssuerUriService {

    private final AuthvaneProperties authvaneProperties;

    public String forPlatform() {
        return normalizeBaseUrl() + "/" + ReservedNames.PLATFORM;
    }

    public String forApp(String appSlug) {
        if (appSlug == null || appSlug.isBlank()) {
            throw new IllegalArgumentException("appSlug cannot be null or empty");
        }
        return normalizeBaseUrl() + "/" + appSlug.trim();
    }

    private String normalizeBaseUrl() {
        String baseUrl = authvaneProperties.getPublicBaseUrl();
        if (baseUrl == null || baseUrl.isBlank()) {
            baseUrl = "http://localhost:8080";
        }
        while (baseUrl.endsWith("/")) {
            baseUrl = baseUrl.substring(0, baseUrl.length() - 1);
        }
        return baseUrl;
    }
}
