package com.company.uaa.service;

import com.company.uaa.config.security.AppManagerPrincipal;
import com.company.uaa.model.AppMembership;
import java.util.UUID;

public interface AppAccessGuardService {
    public AppMembership requireMember(UUID appId);

    public AppMembership requireMember(UUID appId, UUID managerId);

    public AppMembership requirePrimaryOwner(UUID appId);

    public AppManagerPrincipal getCurrentAppManagerPrincipal();
}
