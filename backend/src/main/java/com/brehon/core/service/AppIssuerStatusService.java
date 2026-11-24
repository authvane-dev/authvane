package com.brehon.core.service;

public interface AppIssuerStatusService {
    boolean isActive(String appSlug);

    void evict(String appSlug);
}
