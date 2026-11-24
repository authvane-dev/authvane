package com.authvane.core.service;

import com.authvane.core.config.security.AppManagerPrincipal;
import com.authvane.core.model.AppMembership;
import java.util.UUID;

public interface AppAccessGuardService {
    public AppMembership requireMember(UUID appId);

    public AppMembership requireMember(UUID appId, UUID managerId);

    public AppMembership requirePrimaryOwner(UUID appId);

    public AppManagerPrincipal getCurrentAppManagerPrincipal();
}
