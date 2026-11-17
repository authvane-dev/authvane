package com.company.uaa.service.manager;

import com.company.uaa.dto.manager.ManagerResponse;
import java.util.List;
import java.util.UUID;

public interface AppManagerMembershipService {
    public List<ManagerResponse> listManagers(UUID appId);

    public void removeManager(UUID appId, UUID callerManagerId, UUID targetManagerId);
}
