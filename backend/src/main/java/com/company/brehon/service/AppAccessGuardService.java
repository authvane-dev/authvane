package com.company.brehon.service;

import com.company.brehon.config.security.AppManagerPrincipal;
import com.company.brehon.model.AppMembership;
import java.util.UUID;

public interface AppAccessGuardService {
    public AppMembership requireMember(UUID appId);

    public AppMembership requireMember(UUID appId, UUID managerId);

    public AppMembership requirePrimaryOwner(UUID appId);

    public AppManagerPrincipal getCurrentAppManagerPrincipal();
}
