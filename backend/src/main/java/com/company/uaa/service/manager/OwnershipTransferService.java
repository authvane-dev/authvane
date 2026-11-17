package com.company.uaa.service.manager;

import java.util.UUID;

public interface OwnershipTransferService {
    public void transferOwnership(UUID appId, UUID currentOwnerManagerId, UUID targetManagerId);
}
