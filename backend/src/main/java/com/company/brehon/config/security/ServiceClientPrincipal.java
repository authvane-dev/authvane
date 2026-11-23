package com.company.brehon.config.security;

import java.security.Principal;
import java.util.UUID;

public record ServiceClientPrincipal(UUID clientId, UUID appId) implements Principal {
    @Override
    public String getName() {
        return "CLIENT:" + clientId;
    }
}
