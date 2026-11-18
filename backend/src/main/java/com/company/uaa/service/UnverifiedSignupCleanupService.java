package com.company.uaa.service;

public interface UnverifiedSignupCleanupService {
    public void run();

    public int cleanUnverifiedSignups();
}
