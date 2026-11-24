package com.authvane.core.service;

import com.authvane.core.dto.ManagerResponse;
import com.authvane.core.dto.PagedResponse;
import java.util.UUID;
import org.springframework.data.domain.Pageable;

public interface AppManagerMembershipService {
    public PagedResponse<ManagerResponse> listManagers(UUID appId, Pageable pageable);

    public void removeManager(UUID appId, UUID callerManagerId, UUID targetManagerId);
}
