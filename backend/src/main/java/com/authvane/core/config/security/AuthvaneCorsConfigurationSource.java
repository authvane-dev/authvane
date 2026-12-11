package com.authvane.core.config.security;

import com.authvane.core.config.AuthvaneProperties;
import com.authvane.core.model.App;
import com.authvane.core.model.AppStatus;
import com.authvane.core.repository.AppRepository;
import com.authvane.core.service.AllowedOriginsCacheService;
import jakarta.servlet.http.HttpServletRequest;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;

@Component
@RequiredArgsConstructor
public class AuthvaneCorsConfigurationSource implements CorsConfigurationSource {

    private static final Pattern SERVICE_PATH = Pattern.compile("^/v1/[^/]+/service/.*");
    private static final Pattern AUTH_PATH =
            Pattern.compile("^/v1/([^/]+)/(?:auth|account)(?:/.*)?$");

    private static final List<String> STANDARD_METHODS =
            List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS");
    private static final List<String> READONLY_METHODS = List.of("GET", "OPTIONS");
    private static final List<String> STANDARD_HEADERS = List.of("Authorization", "Content-Type");
    private static final long PREFLIGHT_MAX_AGE_SECONDS = 600L;

    private final AuthvaneProperties authvaneProperties;
    private final AllowedOriginsCacheService allowedOriginsCache;
    private final AppRepository appRepository;

    @Override
    public CorsConfiguration getCorsConfiguration(HttpServletRequest request) {
        String path = request.getRequestURI();
        if (path == null) {
            return null;
        }

        // Service-to-service endpoints: CORS explicitly disabled
        if (SERVICE_PATH.matcher(path).matches()) {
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
        Matcher authMatcher = AUTH_PATH.matcher(path);
        if (authMatcher.matches()) {
            String appSlug = authMatcher.group(1);
            Optional<App> app = appRepository.findBySlug(appSlug);
            Set<String> allowed = new LinkedHashSet<>();
            if (authvaneProperties.getConsoleOrigin() != null
                    && !authvaneProperties.getConsoleOrigin().isBlank()) {
                allowed.add(authvaneProperties.getConsoleOrigin().trim());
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
        String consoleOrigin = authvaneProperties.getConsoleOrigin();
        if (consoleOrigin != null && !consoleOrigin.isBlank()) {
            config.setAllowedOrigins(List.of(consoleOrigin.trim()));
        }
        config.setAllowedMethods(STANDARD_METHODS);
        config.setAllowedHeaders(STANDARD_HEADERS);
        config.setAllowCredentials(false);
        config.setMaxAge(PREFLIGHT_MAX_AGE_SECONDS);
        return config;
    }
}
