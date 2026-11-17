package com.company.uaa.controller.support;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Collections;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class ClientIpResolver {

    private final List<String> trustedProxies;

    public ClientIpResolver(@Value("${uaa.trusted-proxies:}") List<String> trustedProxies) {
        this.trustedProxies = trustedProxies != null ? trustedProxies : Collections.emptyList();
    }

    public String resolveClientIp(HttpServletRequest request) {
        if (request == null) {
            return "unknown";
        }

        String remoteAddr = request.getRemoteAddr();
        if (remoteAddr == null) {
            return "unknown";
        }

        // Only trust X-Forwarded-For if request comes directly from a configured trusted proxy
        if (isTrustedProxy(remoteAddr)) {
            String forwardedFor = request.getHeader("X-Forwarded-For");
            if (forwardedFor != null && !forwardedFor.isBlank()) {
                // X-Forwarded-For can contain a comma-separated list of IPs: "client, proxy1,
                // proxy2"
                String[] parts = forwardedFor.split(",");
                if (parts.length > 0 && !parts[0].trim().isEmpty()) {
                    return parts[0].trim();
                }
            }
        }

        return remoteAddr;
    }

    private boolean isTrustedProxy(String ip) {
        if (trustedProxies.isEmpty()) {
            return false;
        }
        return trustedProxies.contains(ip);
    }
}
