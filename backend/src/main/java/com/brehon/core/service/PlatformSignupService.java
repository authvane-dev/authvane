package com.brehon.core.service;

import com.brehon.core.dto.PlatformSignupRequest;

public interface PlatformSignupService {
    public void signup(PlatformSignupRequest request, String clientIp);
}
