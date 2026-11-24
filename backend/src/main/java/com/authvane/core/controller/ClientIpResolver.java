package com.authvane.core.controller;

import jakarta.servlet.http.HttpServletRequest;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class ClientIpResolver {

    private static final Pattern IP_LITERAL = Pattern.compile("^[0-9A-Fa-f:.]+$");

    private final Set<String> trustedProxies;

    public ClientIpResolver(@Value("${authvane.trusted-proxies:}") List<String> trustedProxies) {
        this.trustedProxies =
                trustedProxies == null
                        ? Set.of()
                        : trustedProxies.stream()
                                .map(ClientIpResolver::canonicalIp)
                                .filter(Objects::nonNull)
                                .collect(Collectors.toUnmodifiableSet());
    }

    /** Returns the canonical form of an IP literal, or null when the value is not an IP literal. */
    private static String canonicalIp(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.startsWith("[") && trimmed.endsWith("]")) {
            trimmed = trimmed.substring(1, trimmed.length() - 1);
        }
        if (trimmed.isEmpty() || !IP_LITERAL.matcher(trimmed).matches()) {
            return null;
        }
        try {
            return InetAddress.getByName(trimmed).getHostAddress();
        } catch (UnknownHostException e) {
            return null;
        }
    }

    public String resolveClientIp(HttpServletRequest request) {
        if (request == null) {
            return "unknown";
        }

        String remoteAddr = request.getRemoteAddr();
        if (remoteAddr == null) {
            return "unknown";
        }

        if (!isTrustedProxy(remoteAddr)) {
            return remoteAddr;
        }

        String forwardedFor = request.getHeader("X-Forwarded-For");
        if (forwardedFor == null || forwardedFor.isBlank()) {
            return remoteAddr;
        }

        // Walk from right to left: the right-most entry was appended by the closest proxy.
        // The first entry that is not a trusted proxy is the real client address.
        String[] parts = forwardedFor.split(",");
        for (int i = parts.length - 1; i >= 0; i--) {
            String candidate = parts[i].trim();
            if (candidate.isEmpty()) {
                continue;
            }
            if (!isTrustedProxy(candidate)) {
                return candidate;
            }
        }

        return remoteAddr;
    }

    private boolean isTrustedProxy(String ip) {
        if (trustedProxies.isEmpty()) {
            return false;
        }
        String canonical = canonicalIp(ip);
        return canonical != null && trustedProxies.contains(canonical);
    }
}
