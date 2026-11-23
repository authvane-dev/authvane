package com.company.brehon.service;

import com.company.brehon.model.App;
import com.company.brehon.model.AppManager;
import com.company.brehon.model.Client;
import com.company.brehon.model.Tenant;
import com.company.brehon.model.User;
import com.nimbusds.jose.JOSEObjectType;
import java.util.Collection;

public interface AccessTokenIssuerService {
    public static final JOSEObjectType ACCESS_TOKEN_TYPE = new JOSEObjectType("at+jwt");
    public static final String PLATFORM_CONSOLE_AUDIENCE = "brehon-console";

    public IssuedAccessToken issueForUser(
            User user, App app, Tenant tenant, Client client, Collection<String> roleNames);

    public IssuedAccessToken issueForAppManager(AppManager appManager);
}
