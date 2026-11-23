package com.company.brehon.service;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

public final class ReservedNames {

    /** Path segment and issuer suffix of the platform (App Manager) realm. */
    public static final String PLATFORM = "platform";

    private static final Set<String> RESERVED_APP_SLUGS =
            Set.of(PLATFORM, "admin", "api", ".well-known", "swagger-ui", "actuator", "problems");

    private static final Pattern VERSION_SEGMENT = Pattern.compile("^v[0-9]+$");

    private ReservedNames() {}

    public static boolean isReservedAppSlug(String slug) {
        if (slug == null) {
            return false;
        }
        String normalized = slug.toLowerCase(Locale.ROOT);
        return RESERVED_APP_SLUGS.contains(normalized)
                || VERSION_SEGMENT.matcher(normalized).matches();
    }
}
