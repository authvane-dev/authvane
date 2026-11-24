package com.authvane.core.service;

import java.util.UUID;

public interface OwnershipTransferService {
    public void transferOwnership(UUID appId, UUID currentOwnerManagerId, UUID targetManagerId);
}
