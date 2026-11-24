package com.authvane.core.service;

public interface UnverifiedSignupCleanupService {
    public void run();

    public int cleanUnverifiedSignups();
}
