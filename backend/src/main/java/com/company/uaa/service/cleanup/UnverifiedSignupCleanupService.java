package com.company.uaa.service.cleanup;

public interface UnverifiedSignupCleanupService {
    public void run();

    public int cleanUnverifiedSignups();
}
