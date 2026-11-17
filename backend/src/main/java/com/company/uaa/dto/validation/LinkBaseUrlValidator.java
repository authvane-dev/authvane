package com.company.uaa.dto.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.net.URI;

public class LinkBaseUrlValidator implements ConstraintValidator<ValidLinkBaseUrl, String> {

    private static final int MAX_LENGTH = 500;

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        if (value == null || value.isBlank()) {
            return true;
        }

        String trimmed = value.trim();

        if (trimmed.length() > MAX_LENGTH) {
            return false;
        }

        // Cannot contain query (?) or fragment (#)
        if (trimmed.contains("?") || trimmed.contains("#")) {
            return false;
        }

        try {
            URI uri = URI.create(trimmed);
            String scheme = uri.getScheme();
            if (scheme == null) {
                return false;
            }

            if ("https".equalsIgnoreCase(scheme)) {
                return uri.getHost() != null && !uri.getHost().isBlank();
            } else if ("http".equalsIgnoreCase(scheme)) {
                String host = uri.getHost();
                return host != null
                        && ("localhost".equalsIgnoreCase(host) || "127.0.0.1".equals(host));
            }

            return false;
        } catch (Exception e) {
            return false;
        }
    }
}
