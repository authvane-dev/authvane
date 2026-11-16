package com.company.uaa.service.mail;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class EmailLinkBuilder {

    private final String consoleOrigin;

    public EmailLinkBuilder(@Value("${uaa.console-origin:http://localhost:4200}") String consoleOrigin) {
        this.consoleOrigin = trimTrailingSlash(consoleOrigin);
    }

    public String forApp(String appSlug, String emailLinkBaseUrl, EmailLinkType linkType, String rawToken) {
        return urlForApp(appSlug, emailLinkBaseUrl, linkType) + "#token=" + rawToken;
    }

    public String urlForApp(String appSlug, String emailLinkBaseUrl, EmailLinkType linkType) {
        if (emailLinkBaseUrl != null && !emailLinkBaseUrl.isBlank()) {
            String baseUrl = trimTrailingSlash(emailLinkBaseUrl.trim());
            return baseUrl + "/" + linkType.getPath();
        }

        return consoleOrigin + "/" + appSlug + "/" + linkType.getPath();
    }

    public String loginUrlForApp(String appSlug) {
        return consoleOrigin + "/" + appSlug + "/login";
    }

    public String forPlatform(EmailLinkType linkType, String rawToken) {
        return consoleOrigin + "/platform/" + linkType.getPath() + "#token=" + rawToken;
    }

    private static String trimTrailingSlash(String url) {
        if (url == null) {
            return "";
        }
        while (url.endsWith("/")) {
            url = url.substring(0, url.length() - 1);
        }
        return url;
    }
}
