package com.company.brehon.service.impl;

import com.company.brehon.config.security.AppManagerPrincipal;
import com.company.brehon.config.security.AppUserPrincipal;
import com.company.brehon.config.security.ServiceClientPrincipal;
import com.company.brehon.service.ActorContextService;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

@Service
public class ActorContextServiceImpl implements ActorContextService {

    public static final String SYSTEM_ACTOR = "SYSTEM";

    public String getCurrentActor() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || !authentication.isAuthenticated()
                || "anonymousUser".equals(authentication.getPrincipal())) {
            return SYSTEM_ACTOR;
        }

        Object principal = authentication.getPrincipal();
        if (principal instanceof AppManagerPrincipal m) {
            return "APP_MANAGER:" + m.appManagerId();
        } else if (principal instanceof AppUserPrincipal u) {
            return "USER:" + u.userId();
        } else if (principal instanceof ServiceClientPrincipal c) {
            return "CLIENT:" + c.clientId();
        }

        String name = authentication.getName();
        if (name == null || name.isBlank()) {
            return SYSTEM_ACTOR;
        }

        // If already prefixed, return as is
        if (name.startsWith("APP_MANAGER:")
                || name.startsWith("USER:")
                || name.startsWith("CLIENT:")) {
            return name;
        }

        return name;
    }
}
