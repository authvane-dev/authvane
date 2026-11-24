package com.brehon.core.service;

import com.brehon.core.model.App;
import com.brehon.core.model.AppManager;
import com.brehon.core.model.Client;
import com.brehon.core.model.Tenant;
import com.brehon.core.model.User;
import com.nimbusds.jose.JOSEObjectType;
import java.util.Collection;

public interface AccessTokenIssuerService {
    public static final JOSEObjectType ACCESS_TOKEN_TYPE = new JOSEObjectType("at+jwt");
    public static final String PLATFORM_CONSOLE_AUDIENCE = "brehon-console";

    public IssuedAccessToken issueForUser(
            User user, App app, Tenant tenant, Client client, Collection<String> roleNames);

    public IssuedAccessToken issueForAppManager(AppManager appManager);
}
