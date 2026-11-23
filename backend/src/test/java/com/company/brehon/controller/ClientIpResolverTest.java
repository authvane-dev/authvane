package com.company.brehon.controller;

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

    @Test
    @DisplayName(
            "IPv6 full vs compact notation matches when trusted proxy is ::1 and remoteAddr is 0:0:0:0:0:0:0:1")
    void ipv6FullVsCompactTrustedMatches() {
        ClientIpResolver resolver = new ClientIpResolver(List.of("::1"));

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("0:0:0:0:0:0:0:1");
        request.addHeader("X-Forwarded-For", "203.0.113.7");

        String ip = resolver.resolveClientIp(request);
        assertEquals("203.0.113.7", ip);
    }

    @Test
    @DisplayName(
            "IPv6 compact vs full notation matches when trusted proxy is 0:0:0:0:0:0:0:1 and remoteAddr is ::1")
    void ipv6CompactVsFullTrustedMatches() {
        ClientIpResolver resolver = new ClientIpResolver(List.of("0:0:0:0:0:0:0:1"));

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("::1");
        request.addHeader("X-Forwarded-For", "203.0.113.7");

        String ip = resolver.resolveClientIp(request);
        assertEquals("203.0.113.7", ip);
    }

    @Test
    @DisplayName("Hostnames in trusted-proxies are ignored without DNS resolution")
    void hostnameInTrustedProxiesIsIgnored() {
        ClientIpResolver resolver = new ClientIpResolver(List.of("localhost"));

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("127.0.0.1");
        request.addHeader("X-Forwarded-For", "203.0.113.7");

        String ip = resolver.resolveClientIp(request);
        assertEquals("127.0.0.1", ip);
    }

    @Test
    @DisplayName(
            "Non-IP literal entries like 'unknown' in X-Forwarded-For are treated as untrusted")
    void unknownInXForwardedForIsReturnedAsUntrusted() {
        ClientIpResolver resolver = new ClientIpResolver(List.of("127.0.0.1"));

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("127.0.0.1");
        request.addHeader("X-Forwarded-For", "unknown, 127.0.0.1");

        String ip = resolver.resolveClientIp(request);
        assertEquals("unknown", ip);
    }

    @Test
    @DisplayName("IPv6 arbitrary zero-padded representation matches canonical representation")
    void ipv6ZeroPaddedMatches() {
        ClientIpResolver resolver = new ClientIpResolver(List.of("2001:db8::1"));

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("2001:0db8:0000:0000:0000:0000:0000:0001");
        request.addHeader("X-Forwarded-For", "198.51.100.25");

        String ip = resolver.resolveClientIp(request);
        assertEquals("198.51.100.25", ip);
    }
}
