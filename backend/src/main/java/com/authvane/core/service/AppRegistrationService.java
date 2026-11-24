package com.authvane.core.service;

import com.authvane.core.dto.AppRegisterRequest;

public interface AppRegistrationService {
    public void register(
            String appSlug,
            AppRegisterRequest request,
            String authorizationHeader,
            String originHeader,
            String clientIp);
}
