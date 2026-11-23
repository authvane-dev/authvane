package com.company.brehon.service;

import com.company.brehon.dto.ManagerResponse;
import com.company.brehon.dto.PagedResponse;
import java.util.UUID;
import org.springframework.data.domain.Pageable;

public interface AppManagerMembershipService {
    public PagedResponse<ManagerResponse> listManagers(UUID appId, Pageable pageable);

    public void removeManager(UUID appId, UUID callerManagerId, UUID targetManagerId);
}
