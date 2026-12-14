package com.authvane.core.service;

import com.authvane.core.model.App;
import com.authvane.core.model.AppManager;
import com.authvane.core.model.Client;
import com.authvane.core.model.Tenant;
import com.authvane.core.model.User;
import com.nimbusds.jose.JOSEObjectType;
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
