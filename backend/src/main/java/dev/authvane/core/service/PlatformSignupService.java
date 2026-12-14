package dev.authvane.core.service;

import dev.authvane.core.dto.PlatformSignupRequest;

public interface PlatformSignupService {
    public void signup(PlatformSignupRequest request, String clientIp);
}
