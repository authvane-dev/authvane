package dev.authvane.core.service;

import dev.authvane.core.model.App;
import dev.authvane.core.model.Client;
import dev.authvane.core.model.FederatedLoginAttempt;
import dev.authvane.core.model.IdentityProvider;

/** Captures the first-factor sign-in context needed to issue a session after MFA succeeds. */
public record MfaFirstFactorContext(
        App app,
        Client client,
        IdentityProvider identityProvider,
        FederatedLoginAttempt federatedLoginAttempt,
        String loginMethod,
        String scope,
        String nonce) {

    public static MfaFirstFactorContext platformPassword() {
        return new MfaFirstFactorContext(null, null, null, null, "PASSWORD", null, null);
    }

    public static MfaFirstFactorContext appPassword(App app, Client client) {
        return appPassword(app, client, null, null);
    }

    public static MfaFirstFactorContext appPassword(
            App app, Client client, String scope, String nonce) {
        return new MfaFirstFactorContext(app, client, null, null, "PASSWORD", scope, nonce);
    }

    public static MfaFirstFactorContext appFederated(
            App app,
            Client client,
            IdentityProvider identityProvider,
            FederatedLoginAttempt attempt,
            String providerAlias) {
        return appFederated(app, client, identityProvider, attempt, providerAlias, null, null);
    }

    public static MfaFirstFactorContext appFederated(
            App app,
            Client client,
            IdentityProvider identityProvider,
            FederatedLoginAttempt attempt,
            String providerAlias,
            String scope,
            String nonce) {
        return new MfaFirstFactorContext(
                app, client, identityProvider, attempt, providerAlias, scope, nonce);
    }
}
