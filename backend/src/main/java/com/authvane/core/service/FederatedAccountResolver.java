package com.authvane.core.service;

import com.authvane.core.model.App;
import com.authvane.core.model.IdentityProvider;
import com.authvane.core.model.User;

public interface FederatedAccountResolver {

    User resolveOrCreateUser(
            App app, IdentityProvider provider, ExternalIdentity identity, String tenantSlug);
}
