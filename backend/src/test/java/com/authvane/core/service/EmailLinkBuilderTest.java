package com.authvane.core.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.authvane.core.service.impl.EmailLinkServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class EmailLinkBuilderTest {

    private EmailLinkService linkBuilder;

    @BeforeEach
    void setUp() {
        linkBuilder = new EmailLinkServiceImpl("https://console.authvane.company.com");
    }

    @Test
    @DisplayName("forPlatform should produce correct platform verification link")
    void testForPlatform() {
        String link = linkBuilder.forPlatform(EmailLinkType.VERIFY_EMAIL, "sample-token-123");
        assertEquals(
                "https://console.authvane.company.com/platform/verify-email#token=sample-token-123",
                link);
    }

    @Test
    @DisplayName(
            "forApp with null or blank emailLinkBaseUrl should default to console origin and appSlug")
    void testForAppDefault() {
        String link =
                linkBuilder.forApp(
                        "my-app", null, EmailLinkType.RESET_PASSWORD, "sample-token-456");
        assertEquals(
                "https://console.authvane.company.com/my-app/reset-password#token=sample-token-456",
                link);
    }

    @Test
    @DisplayName("forApp with emailLinkBaseUrl should use app custom domain without double slashes")
    void testForAppCustomUrl() {
        String linkWithTrailingSlash =
                linkBuilder.forApp(
                        "my-app",
                        "https://app.client.com/",
                        EmailLinkType.ACCEPT_INVITATION,
                        "token-789");
        assertEquals(
                "https://app.client.com/accept-invitation#token=token-789", linkWithTrailingSlash);

        String linkWithoutTrailingSlash =
                linkBuilder.forApp(
                        "my-app",
                        "https://app.client.com",
                        EmailLinkType.ACCEPT_INVITATION,
                        "token-789");
        assertEquals(
                "https://app.client.com/accept-invitation#token=token-789",
                linkWithoutTrailingSlash);
    }

    @Test
    @DisplayName("urlForApp should produce correct base url paths for custom base url and fallback")
    void testUrlForApp() {
        assertEquals(
                "https://app.client.com/verify-email",
                linkBuilder.urlForApp(
                        "my-app", "https://app.client.com", EmailLinkType.VERIFY_EMAIL));
        assertEquals(
                "https://console.authvane.company.com/my-app/reset-password",
                linkBuilder.urlForApp("my-app", null, EmailLinkType.RESET_PASSWORD));
    }

    @Test
    @DisplayName("forgotPasswordUrlForConsoleAndCustomBase should produce expected url")
    void forgotPasswordUrlForConsoleAndCustomBase() {
        assertEquals(
                "https://console.authvane.company.com/my-app/forgot-password",
                linkBuilder.urlForApp("my-app", null, EmailLinkType.FORGOT_PASSWORD));
        assertEquals(
                "https://app.example.com/forgot-password",
                linkBuilder.urlForApp(
                        "my-app", "https://app.example.com/", EmailLinkType.FORGOT_PASSWORD));
    }
}
