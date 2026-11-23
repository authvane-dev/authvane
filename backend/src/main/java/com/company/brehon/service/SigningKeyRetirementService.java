package com.company.brehon.service;

public interface SigningKeyRetirementService {
    public void run();

    public int retireEligibleKeys();
}
