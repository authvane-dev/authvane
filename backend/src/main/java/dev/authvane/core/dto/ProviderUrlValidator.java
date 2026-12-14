package dev.authvane.core.dto;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.net.URI;

public class ProviderUrlValidator implements ConstraintValidator<ValidProviderUrl, String> {

    private static final int MAX_LENGTH = 1000;

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        if (value == null || value.isBlank()) {
            return true;
        }
        return isValidProviderUrl(value, true);
    }

    public static boolean isValidProviderUrl(String value, boolean allowLocalhostHttp) {
        if (value == null || value.isBlank()) {
            return false;
        }
        String trimmed = value.trim();
        if (trimmed.length() > MAX_LENGTH || trimmed.contains("#")) {
            return false;
        }
        try {
            URI uri = URI.create(trimmed);
            String scheme = uri.getScheme();
            String host = uri.getHost();
            if (scheme == null || host == null || host.isBlank()) {
                return false;
            }
            if ("https".equalsIgnoreCase(scheme)) {
                return true;
            }
            if (allowLocalhostHttp && "http".equalsIgnoreCase(scheme)) {
                return "localhost".equalsIgnoreCase(host) || "127.0.0.1".equals(host);
            }
            return false;
        } catch (Exception ex) {
            return false;
        }
    }
}
