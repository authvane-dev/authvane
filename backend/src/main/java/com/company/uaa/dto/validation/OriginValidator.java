package com.company.uaa.dto.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.net.URI;

public class OriginValidator implements ConstraintValidator<ValidOrigin, String> {

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        if (value == null || value.isBlank()) {
            return false;
        }

        String origin = value.trim();

        try {
            URI uri = URI.create(origin);
            String scheme = uri.getScheme();
            String host = uri.getHost();

            if (scheme == null || host == null) {
                return false;
            }

            // Must be HTTPS or http://localhost (or localhost IPv4/IPv6 if applicable, but spec
            // says http://localhost)
            if ("http".equalsIgnoreCase(scheme)) {
                if (!"localhost".equalsIgnoreCase(host) && !"127.0.0.1".equalsIgnoreCase(host)) {
                    return false;
                }
            } else if (!"https".equalsIgnoreCase(scheme)) {
                return false;
            }

            // Origin must NOT have path (except empty or single slash), query, or fragment
            String rawPath = uri.getRawPath();
            if (rawPath != null && !rawPath.isEmpty() && !rawPath.equals("/")) {
                return false;
            }

            if (uri.getRawQuery() != null || uri.getRawFragment() != null) {
                return false;
            }

            // Must not contain trailing slash in the origin representation
            if (origin.endsWith("/")) {
                return false;
            }

            return true;
        } catch (Exception e) {
            return false;
        }
    }
}
