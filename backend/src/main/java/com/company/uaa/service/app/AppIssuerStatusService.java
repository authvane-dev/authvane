package com.company.uaa.service.app;

public interface AppIssuerStatusService {
    boolean isActive(String appSlug);

    void evict(String appSlug);
}
