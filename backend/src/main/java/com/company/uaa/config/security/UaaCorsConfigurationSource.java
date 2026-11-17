package com.company.uaa.config.security;

import com.company.uaa.config.UaaProperties;
import com.company.uaa.model.entity.App;
import com.company.uaa.model.enums.AppStatus;
import com.company.uaa.repository.AppRepository;
import com.company.uaa.service.client.AllowedOriginsCacheService;
import jakarta.servlet.http.HttpServletRequest;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;

@Component
@RequiredArgsConstructor
public class UaaCorsConfigurationSource implements CorsConfigurationSource {

    private static final List<String> STANDARD_METHODS =
            List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS");
    private static final List<String> READONLY_METHODS = List.of("GET", "OPTIONS");
    private static final List<String> STANDARD_HEADERS = List.of("Authorization", "Content-Type");
    private static final long PREFLIGHT_MAX_AGE_SECONDS = 600L;

    private final UaaProperties uaaProperties;
    private final AllowedOriginsCacheService allowedOriginsCache;
    private final AppRepository appRepository;

    @Override
    public CorsConfiguration getCorsConfiguration(HttpServletRequest request) {
        String path = request.getRequestURI();
        if (path == null) {
            return null;
        }

        // Service-to-service endpoints: CORS explicitly disabled
        if (path.matches("^/[^/]+/service/.*")) {
            return null;
        }

        // Well-known JWKS endpoints: Open to all origins, read-only
        if (path.startsWith("/.well-known/")
                || path.matches("^/[^/]+/\\.well-known/.*")
                || path.startsWith("/platform/.well-known/")) {
            CorsConfiguration config = new CorsConfiguration();
            config.setAllowedOriginPatterns(List.of("*"));
            config.setAllowedMethods(READONLY_METHODS);
            config.setAllowedHeaders(STANDARD_HEADERS);
            config.setAllowCredentials(false);
            config.setMaxAge(PREFLIGHT_MAX_AGE_SECONDS);
            return config;
        }

        // App-specific auth endpoints: console origin + allowed origins of public clients
        if (path.matches("^/[^/]+/auth/.*")) {
            String appSlug = extractFirstSegment(path);
            Optional<App> app = appRepository.findBySlug(appSlug);
            Set<String> allowed = new LinkedHashSet<>();
            if (uaaProperties.getConsoleOrigin() != null
                    && !uaaProperties.getConsoleOrigin().isBlank()) {
                allowed.add(uaaProperties.getConsoleOrigin().trim());
            }

            if (app.isPresent() && app.get().getStatus() == AppStatus.ACTIVE) {
                allowed.addAll(allowedOriginsCache.getAllowedOrigins(app.get().getId()));
            }

            CorsConfiguration config = new CorsConfiguration();
            config.setAllowedOrigins(new ArrayList<>(allowed));
            config.setAllowedMethods(STANDARD_METHODS);
            config.setAllowedHeaders(STANDARD_HEADERS);
            config.setAllowCredentials(false);
            config.setMaxAge(PREFLIGHT_MAX_AGE_SECONDS);
            return config;
        }

        // Default for /api/v1/**, /platform/**, and management console: Console origin only
        CorsConfiguration config = new CorsConfiguration();
        String consoleOrigin = uaaProperties.getConsoleOrigin();
        if (consoleOrigin != null && !consoleOrigin.isBlank()) {
            config.setAllowedOrigins(List.of(consoleOrigin.trim()));
        }
        config.setAllowedMethods(STANDARD_METHODS);
        config.setAllowedHeaders(STANDARD_HEADERS);
        config.setAllowCredentials(false);
        config.setMaxAge(PREFLIGHT_MAX_AGE_SECONDS);
        return config;
    }

    private String extractFirstSegment(String path) {
        String trimmed = path.startsWith("/") ? path.substring(1) : path;
        int nextSlash = trimmed.indexOf('/');
        return nextSlash > 0 ? trimmed.substring(0, nextSlash) : trimmed;
    }
}
