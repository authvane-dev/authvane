package dev.authvane.core.service;

public interface IssuerUriService {
    public String forPlatform();

    public String forApp(String appSlug);
}
