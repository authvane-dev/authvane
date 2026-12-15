package dev.authvane.core.service;

import dev.authvane.core.dto.PlatformSignupRequest;

public interface PlatformSignupService {
    void ensureSignupOpen();

    public void signup(PlatformSignupRequest request, String clientIp);
}
