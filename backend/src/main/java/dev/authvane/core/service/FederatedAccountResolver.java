package dev.authvane.core.service;

import dev.authvane.core.model.App;
import dev.authvane.core.model.IdentityProvider;
import dev.authvane.core.model.User;

public interface FederatedAccountResolver {

    User resolveOrCreateUser(
            App app, IdentityProvider provider, ExternalIdentity identity, String tenantSlug);
}
