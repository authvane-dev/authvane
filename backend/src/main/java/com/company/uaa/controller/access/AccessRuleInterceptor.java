package com.company.uaa.controller.access;

import com.company.uaa.config.security.AppManagerPrincipal;
import com.company.uaa.service.access.AppAccessGuardService;
import com.company.uaa.service.access.TenantAccessGuardService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Collections;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;

@Component
@RequiredArgsConstructor
public class AccessRuleInterceptor implements HandlerInterceptor {

    private final AppAccessGuardService appAccessGuard;
    private final TenantAccessGuardService tenantAccessGuard;

    @Override
    public boolean preHandle(
            HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!(handler instanceof HandlerMethod handlerMethod)) {
            return true;
        }
        Access access = handlerMethod.getMethodAnnotation(Access.class);
        if (access == null) {
            return true;
        }

        Map<String, String> pathVariables = pathVariables(request);

        switch (access.value()) {
            case AUTHENTICATED -> {
                // Authentication is enforced by Spring Security for /api/v1/**
            }
            case APP_MANAGER -> appAccessGuard.getCurrentAppManagerPrincipal();
            case APP_MEMBER -> {
                UUID appId = uuid(pathVariables, "appId");
                if (appId != null) {
                    appAccessGuard.requireMember(appId);
                }
            }
            case APP_PRIMARY_OWNER -> {
                UUID appId = uuid(pathVariables, "appId");
                if (appId != null) {
                    appAccessGuard.requirePrimaryOwner(appId);
                }
            }
            case TENANT_ACCESS -> {
                UUID appId = uuid(pathVariables, "appId");
                UUID tenantId = uuid(pathVariables, "tenantId");
                if (appId != null && tenantId != null) {
                    tenantAccessGuard.require(appId, tenantId);
                }
            }
            case TENANT_APP_MANAGER -> {
                UUID appId = uuid(pathVariables, "appId");
                UUID tenantId = uuid(pathVariables, "tenantId");
                if (appId != null && tenantId != null) {
                    tenantAccessGuard.requireAppManager(appId, tenantId);
                }
            }
            case APP_MEMBER_OR_TENANT_MANAGER -> {
                UUID appId = uuid(pathVariables, "appId");
                if (appId != null) {
                    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
                    if (auth != null && auth.getPrincipal() instanceof AppManagerPrincipal) {
                        appAccessGuard.requireMember(appId);
                    } else {
                        tenantAccessGuard.requireTenantManagerOfApp(appId);
                    }
                }
            }
        }
        return true;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, String> pathVariables(HttpServletRequest request) {
        Object attribute = request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE);
        return attribute instanceof Map<?, ?> map
                ? (Map<String, String>) map
                : Collections.emptyMap();
    }

    /**
     * Returns null when the value is not a valid UUID so that Spring's argument binding can reject
     * the request with 400 before the handler runs. Throws when the variable is missing, because
     * that is a mapping mistake, not a client error.
     */
    private static UUID uuid(Map<String, String> pathVariables, String name) {
        String value = pathVariables.get(name);
        if (value == null) {
            throw new IllegalStateException(
                    "Access rule requires path variable '" + name + "' but it is not mapped");
        }
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
