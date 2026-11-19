package com.company.uaa.service;

import com.company.uaa.dto.ManagerResponse;
import com.company.uaa.dto.PagedResponse;
import java.util.UUID;
import org.springframework.data.domain.Pageable;

public interface AppManagerMembershipService {
    public PagedResponse<ManagerResponse> listManagers(UUID appId, Pageable pageable);

    public void removeManager(UUID appId, UUID callerManagerId, UUID targetManagerId);
}
