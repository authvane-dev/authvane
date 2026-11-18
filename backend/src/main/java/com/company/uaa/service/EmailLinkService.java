package com.company.uaa.service.mail;

public interface EmailLinkService {
    public String forApp(
            String appSlug, String emailLinkBaseUrl, EmailLinkType linkType, String rawToken);

    public String urlForApp(String appSlug, String emailLinkBaseUrl, EmailLinkType linkType);

    public String loginUrlForApp(String appSlug);

    public String forPlatform(EmailLinkType linkType, String rawToken);
}
