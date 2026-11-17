package com.company.uaa.service.token;

public interface IssuerUriService {
    public String forPlatform();

    public String forApp(String appSlug);
}
