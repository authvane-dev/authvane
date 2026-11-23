package com.company.brehon.service;

public interface UnverifiedSignupCleanupService {
    public void run();

    public int cleanUnverifiedSignups();
}
