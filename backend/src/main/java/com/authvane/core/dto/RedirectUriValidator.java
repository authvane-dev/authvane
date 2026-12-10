package com.authvane.core.dto;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.net.URI;

/**
 * Validates client redirect URIs (absolute, no fragment, HTTPS or localhost HTTP, <= 2000 chars).
 */
public class RedirectUriValidator implements ConstraintValidator<ValidRedirectUri, String> {

    private static final int MAX_LENGTH = 2000;

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        if (value == null || value.isBlank() || !value.equals(value.trim())) {
            return false;
        }
        if (value.length() > MAX_LENGTH || value.contains("#")) {
            return false;
        }

        try {
            URI uri = URI.create(value);
            if (!uri.isAbsolute() || uri.getRawFragment() != null) {
                return false;
            }
            String scheme = uri.getScheme();
            String host = uri.getHost();
            if (scheme == null || host == null || host.isBlank()) {
                return false;
            }
            if ("http".equalsIgnoreCase(scheme)) {
                return "localhost".equalsIgnoreCase(host) || "127.0.0.1".equalsIgnoreCase(host);
            }
            return "https".equalsIgnoreCase(scheme);
        } catch (Exception e) {
            return false;
        }
    }
}
