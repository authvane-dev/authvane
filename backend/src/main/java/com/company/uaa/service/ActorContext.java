package com.company.uaa.service;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * Resolves current actor in standard prefixed format:
 * APP_MANAGER:<id>, USER:<id>, CLIENT:<id>, or SYSTEM.
 */
@Component
public class ActorContext {

    public static final String SYSTEM_ACTOR = "SYSTEM";

    public String getCurrentActor() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated() || "anonymousUser".equals(authentication.getPrincipal())) {
            return SYSTEM_ACTOR;
        }

        String name = authentication.getName();
        if (name == null || name.isBlank()) {
            return SYSTEM_ACTOR;
        }

        // If already prefixed, return as is
        if (name.startsWith("APP_MANAGER:") || name.startsWith("USER:") || name.startsWith("CLIENT:")) {
            return name;
        }

        return name;
    }
}
