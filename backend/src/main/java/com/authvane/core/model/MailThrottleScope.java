package com.authvane.core.model;

import java.util.Objects;
import java.util.UUID;

public record MailThrottleScope(String value, String tag) {

    public static MailThrottleScope platform() {
        return new MailThrottleScope("platform", "platform");
    }

    public static MailThrottleScope app(UUID appId) {
        Objects.requireNonNull(appId, "appId must not be null");
        return new MailThrottleScope(appId.toString(), "app");
    }
}
