package com.company.uaa.controller.support;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ClientIpResolverTest {

    @Test
    @DisplayName("Should ignore X-Forwarded-For when request does not come from a trusted proxy")
    void testUntrustedProxyIgnoresForwardedFor() {
        ClientIpResolver resolver = new ClientIpResolver(List.of("10.0.0.1"));

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("203.0.113.195"); // Not in trusted proxies
        request.addHeader("X-Forwarded-For", "198.51.100.17");

        String ip = resolver.resolveClientIp(request);
        assertEquals("203.0.113.195", ip, "Must use remote address if proxy is not trusted");
    }

    @Test
    @DisplayName("Should use X-Forwarded-For when request comes from a trusted proxy")
    void testTrustedProxyUsesForwardedFor() {
        ClientIpResolver resolver = new ClientIpResolver(List.of("10.0.0.1", "127.0.0.1"));

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("10.0.0.1"); // In trusted proxies
        request.addHeader("X-Forwarded-For", "198.51.100.17, 10.0.0.1");

        String ip = resolver.resolveClientIp(request);
        assertEquals("198.51.100.17", ip, "Must extract client IP from X-Forwarded-For");
    }
}
