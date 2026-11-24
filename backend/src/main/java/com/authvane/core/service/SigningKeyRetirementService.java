package com.authvane.core.service;

public interface SigningKeyRetirementService {
    public void run();

    public int retireEligibleKeys();
}
