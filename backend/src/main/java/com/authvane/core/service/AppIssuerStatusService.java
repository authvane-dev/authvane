package com.authvane.core.service;

public interface AppIssuerStatusService {
    boolean isActive(String appSlug);

    void evict(String appSlug);
}
