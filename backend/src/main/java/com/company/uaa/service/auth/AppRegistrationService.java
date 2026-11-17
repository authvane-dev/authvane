package com.company.uaa.service.auth;

import com.company.uaa.dto.auth.AppRegisterRequest;
import com.company.uaa.model.entity.App;

public interface AppRegistrationService {
    public void register( String appSlug, AppRegisterRequest request, String authorizationHeader, String originHeader, String clientIp);
}
