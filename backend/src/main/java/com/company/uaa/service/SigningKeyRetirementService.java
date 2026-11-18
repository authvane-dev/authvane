package com.company.uaa.service.cleanup;

public interface SigningKeyRetirementService {
    public void run();

    public int retireEligibleKeys();
}
