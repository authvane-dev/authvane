package com.company.brehon.config.security;

import java.util.List;
import java.util.UUID;

public record AppUserPrincipal(
        UUID userId, UUID appId, UUID tenantId, String clientId, List<String> roles) {}
