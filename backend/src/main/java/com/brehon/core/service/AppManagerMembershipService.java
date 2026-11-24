package com.brehon.core.service;

import com.brehon.core.dto.ManagerResponse;
import com.brehon.core.dto.PagedResponse;
import java.util.UUID;
import org.springframework.data.domain.Pageable;

public interface AppManagerMembershipService {
    public PagedResponse<ManagerResponse> listManagers(UUID appId, Pageable pageable);

    public void removeManager(UUID appId, UUID callerManagerId, UUID targetManagerId);
}
