package com.company.uaa.controller.support;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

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

    @Test
    @DisplayName(
            "Spoofed left-most entry is ignored and right-most untrusted candidate is selected")
    void spoofedLeftMostEntryIsIgnored() {
        ClientIpResolver resolver = new ClientIpResolver(List.of("127.0.0.1", "::1"));

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("127.0.0.1");
        request.addHeader("X-Forwarded-For", "1.1.1.1, 9.9.9.9");

        String ip = resolver.resolveClientIp(request);
        assertEquals("9.9.9.9", ip);
    }

    @Test
    @DisplayName("Trusted proxy chain in X-Forwarded-For is skipped")
    void trustedProxyChainIsSkipped() {
        ClientIpResolver resolver = new ClientIpResolver(List.of("127.0.0.1", "::1"));

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("127.0.0.1");
        request.addHeader("X-Forwarded-For", "1.1.1.1, 9.9.9.9, 127.0.0.1");

        String ip = resolver.resolveClientIp(request);
        assertEquals("9.9.9.9", ip);
    }

    @Test
    @DisplayName("All trusted entries fall back to remote address")
    void allTrustedEntriesFallBackToRemoteAddr() {
        ClientIpResolver resolver = new ClientIpResolver(List.of("127.0.0.1", "::1"));

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("127.0.0.1");
        request.addHeader("X-Forwarded-For", "127.0.0.1");

        String ip = resolver.resolveClientIp(request);
        assertEquals("127.0.0.1", ip);
    }

    @Test
    @DisplayName("Untrusted remote address ignores header completely")
    void untrustedRemoteIgnoresHeader() {
        ClientIpResolver resolver = new ClientIpResolver(List.of("127.0.0.1", "::1"));

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("8.8.8.8");
        request.addHeader("X-Forwarded-For", "1.1.1.1");

        String ip = resolver.resolveClientIp(request);
        assertEquals("8.8.8.8", ip);
    }
}
