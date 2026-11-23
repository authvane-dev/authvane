package com.company.brehon.service;

public interface AppIssuerStatusService {
    boolean isActive(String appSlug);

    void evict(String appSlug);
}
