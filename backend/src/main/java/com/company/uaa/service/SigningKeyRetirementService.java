package com.company.uaa.service;

public interface SigningKeyRetirementService {
    public void run();

    public int retireEligibleKeys();
}
