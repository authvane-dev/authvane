package com.brehon.core.service;

import com.brehon.core.dto.AppRegisterRequest;

public interface AppRegistrationService {
    public void register(
            String appSlug,
            AppRegisterRequest request,
            String authorizationHeader,
            String originHeader,
            String clientIp);
}
