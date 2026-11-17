package com.company.uaa.service.manager;

import com.company.uaa.dto.manager.InviteManagerRequest;
import com.company.uaa.dto.manager.ManagerResponse;
import java.util.UUID;

public interface AppManagerInvitationService {
    public ManagerResponse inviteManager(
            UUID appId, UUID inviterManagerId, InviteManagerRequest request);
}
