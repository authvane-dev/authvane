package com.company.uaa.service.platform;

import com.company.uaa.dto.platform.PlatformSignupRequest;

public interface PlatformSignupService {
    public void signup(PlatformSignupRequest request, String clientIp);
}
