package com.brehon.core.service;

public interface UnverifiedSignupCleanupService {
    public void run();

    public int cleanUnverifiedSignups();
}
