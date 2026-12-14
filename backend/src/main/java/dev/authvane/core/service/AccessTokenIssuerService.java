package dev.authvane.core.service;

import com.nimbusds.jose.JOSEObjectType;
import dev.authvane.core.model.App;
import dev.authvane.core.model.AppManager;
import dev.authvane.core.model.Client;
import dev.authvane.core.model.Tenant;
import dev.authvane.core.model.User;
import java.util.Collection;

public interface AccessTokenIssuerService {
    public static final JOSEObjectType ACCESS_TOKEN_TYPE = new JOSEObjectType("at+jwt");
    public static final String PLATFORM_CONSOLE_AUDIENCE = "authvane-console";

    public IssuedAccessToken issueForUser(
            User user, App app, Tenant tenant, Client client, Collection<String> roleNames);

    public IssuedAccessToken issueForUser(
            User user,
            App app,
            Tenant tenant,
            Client client,
            Collection<String> roleNames,
            String scope);

    public IssuedAccessToken issueForAppManager(AppManager appManager);
}
