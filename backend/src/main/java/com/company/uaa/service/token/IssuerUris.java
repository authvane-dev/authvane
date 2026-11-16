package com.company.uaa.service.token;

import com.company.uaa.config.UaaProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class IssuerUris {

    private final UaaProperties uaaProperties;

    public String forPlatform() {
        return normalizeBaseUrl() + "/platform";
    }

    public String forApp(String appSlug) {
        if (appSlug == null || appSlug.isBlank()) {
            throw new IllegalArgumentException("appSlug cannot be null or empty");
        }
        return normalizeBaseUrl() + "/" + appSlug.trim();
    }

    private String normalizeBaseUrl() {
        String baseUrl = uaaProperties.getPublicBaseUrl();
        if (baseUrl == null || baseUrl.isBlank()) {
            baseUrl = "http://localhost:8080";
        }
        while (baseUrl.endsWith("/")) {
            baseUrl = baseUrl.substring(0, baseUrl.length() - 1);
        }
        return baseUrl;
    }
}
