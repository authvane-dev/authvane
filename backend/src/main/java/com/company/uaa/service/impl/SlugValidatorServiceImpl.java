package com.company.uaa.service.app.impl;

import com.company.uaa.controller.error.ApiException;
import com.company.uaa.controller.error.ErrorCode;
import com.company.uaa.service.app.SlugValidatorService;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;

@Service
public class SlugValidatorServiceImpl implements SlugValidatorService {

    private static final Pattern SLUG_PATTERN = Pattern.compile("^[a-z0-9]+(-[a-z0-9]+)*$");
    private static final int MIN_LENGTH = 3;
    private static final int MAX_LENGTH = 63;
    private static final Set<String> RESERVED_SLUGS =
            Set.of(
                    "platform",
                    "admin",
                    "api",
                    ".well-known",
                    "swagger-ui",
                    "actuator",
                    "v3",
                    "problems");

    public boolean isValid(String slug) {
        if (slug == null) {
            return false;
        }
        if (slug.length() < MIN_LENGTH || slug.length() > MAX_LENGTH) {
            return false;
        }
        if (RESERVED_SLUGS.contains(slug.toLowerCase())) {
            return false;
        }
        return SLUG_PATTERN.matcher(slug).matches();
    }

    public void validate(String slug) {
        if (!isValid(slug)) {
            throw new ApiException(ErrorCode.INVALID_SLUG, "Invalid or reserved slug: " + slug);
        }
    }

    public boolean isValidTenantSlug(String slug) {
        if (slug == null) {
            return false;
        }
        if (slug.length() < MIN_LENGTH || slug.length() > MAX_LENGTH) {
            return false;
        }
        return SLUG_PATTERN.matcher(slug).matches();
    }

    public void validateTenantSlug(String slug) {
        if (!isValidTenantSlug(slug)) {
            throw new ApiException(ErrorCode.INVALID_SLUG, "Invalid tenant slug format: " + slug);
        }
    }
}
