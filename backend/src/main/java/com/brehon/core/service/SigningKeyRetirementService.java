package com.brehon.core.service;

public interface SigningKeyRetirementService {
    public void run();

    public int retireEligibleKeys();
}
