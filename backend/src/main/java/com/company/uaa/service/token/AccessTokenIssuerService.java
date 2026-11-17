package com.company.uaa.service.token;

import com.company.uaa.model.entity.App;
import com.company.uaa.model.entity.AppManager;
import com.company.uaa.model.entity.Client;
import com.company.uaa.model.entity.Tenant;
import com.company.uaa.model.entity.User;
import com.nimbusds.jose.JOSEObjectType;
import java.util.Collection;

public interface AccessTokenIssuerService {
    public static final JOSEObjectType ACCESS_TOKEN_TYPE = new JOSEObjectType("at+jwt");
    public static final String PLATFORM_CONSOLE_AUDIENCE = "uaa-console";

    public IssuedAccessToken issueForUser(
            User user, App app, Tenant tenant, Client client, Collection<String> roleNames);

    public IssuedAccessToken issueForAppManager(AppManager appManager);
}
