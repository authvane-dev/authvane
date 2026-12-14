package dev.authvane.core.service;

import dev.authvane.core.config.security.AppManagerPrincipal;
import dev.authvane.core.model.AppMembership;
import java.util.UUID;

public interface AppAccessGuardService {
    public AppMembership requireMember(UUID appId);

    public AppMembership requireMember(UUID appId, UUID managerId);

    public AppMembership requirePrimaryOwner(UUID appId);

    public AppManagerPrincipal getCurrentAppManagerPrincipal();
}
