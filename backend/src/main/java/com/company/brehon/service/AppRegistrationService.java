package com.company.brehon.service;

import com.company.brehon.dto.AppRegisterRequest;

public interface AppRegistrationService {
    public void register(
            String appSlug,
            AppRegisterRequest request,
            String authorizationHeader,
            String originHeader,
            String clientIp);
}
