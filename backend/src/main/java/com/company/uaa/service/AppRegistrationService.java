package com.company.uaa.service;

import com.company.uaa.dto.AppRegisterRequest;

public interface AppRegistrationService {
    public void register(
            String appSlug,
            AppRegisterRequest request,
            String authorizationHeader,
            String originHeader,
            String clientIp);
}
