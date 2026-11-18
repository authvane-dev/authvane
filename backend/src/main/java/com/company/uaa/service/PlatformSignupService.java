package com.company.uaa.service;

import com.company.uaa.dto.PlatformSignupRequest;

public interface PlatformSignupService {
    public void signup(PlatformSignupRequest request, String clientIp);
}
