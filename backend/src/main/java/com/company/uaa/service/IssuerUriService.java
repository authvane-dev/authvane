package com.company.uaa.service;

public interface IssuerUriService {
    public String forPlatform();

    public String forApp(String appSlug);
}
