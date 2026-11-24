package com.authvane.core.service.impl;

import com.authvane.core.controller.ApiException;
import com.authvane.core.controller.ErrorCode;
import com.authvane.core.service.ReservedNames;
import com.authvane.core.service.SlugValidatorService;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;

@Service
public class SlugValidatorServiceImpl implements SlugValidatorService {

    private static final Pattern SLUG_PATTERN = Pattern.compile("^[a-z0-9]+(-[a-z0-9]+)*$");
    private static final int MIN_LENGTH = 3;
    private static final int MAX_LENGTH = 63;

    public boolean isValid(String slug) {
        if (slug == null) {
            return false;
        }
        if (slug.length() < MIN_LENGTH || slug.length() > MAX_LENGTH) {
            return false;
        }
        if (ReservedNames.isReservedAppSlug(slug)) {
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
