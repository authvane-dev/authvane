package com.authvane.core.service;

import com.authvane.core.model.App;
import com.authvane.core.model.Client;
import com.authvane.core.model.FederatedLoginAttempt;
import com.authvane.core.model.IdentityProvider;

/** Captures the first-factor sign-in context needed to issue a session after MFA succeeds. */
public record MfaFirstFactorContext(
        App app,
        Client client,
        IdentityProvider identityProvider,
        FederatedLoginAttempt federatedLoginAttempt,
        String loginMethod) {

    public static MfaFirstFactorContext platformPassword() {
        return new MfaFirstFactorContext(null, null, null, null, "PASSWORD");
    }

    public static MfaFirstFactorContext appPassword(App app, Client client) {
        return new MfaFirstFactorContext(app, client, null, null, "PASSWORD");
    }

    public static MfaFirstFactorContext appFederated(
            App app,
            Client client,
            IdentityProvider identityProvider,
            FederatedLoginAttempt attempt,
            String providerAlias) {
        return new MfaFirstFactorContext(app, client, identityProvider, attempt, providerAlias);
    }
}
