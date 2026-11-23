package com.company.brehon.service;

import com.company.brehon.dto.PlatformSignupRequest;

public interface PlatformSignupService {
    public void signup(PlatformSignupRequest request, String clientIp);
}
