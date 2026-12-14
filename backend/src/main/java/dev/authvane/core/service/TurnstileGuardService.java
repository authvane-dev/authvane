package dev.authvane.core.service;

import dev.authvane.core.model.TurnstileAction;

public interface TurnstileGuardService {

    void verifyPlatform(TurnstileAction action, String token, String remoteIp);

    void verifyApp(
            String appSlug, String clientId, TurnstileAction action, String token, String remoteIp);
}
