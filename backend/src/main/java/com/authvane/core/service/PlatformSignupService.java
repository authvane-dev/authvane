package com.authvane.core.service;

import com.authvane.core.dto.PlatformSignupRequest;

public interface PlatformSignupService {
    public void signup(PlatformSignupRequest request, String clientIp);
}
