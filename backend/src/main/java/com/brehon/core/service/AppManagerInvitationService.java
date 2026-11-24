package com.brehon.core.service;

import com.brehon.core.dto.InviteManagerRequest;
import com.brehon.core.dto.ManagerResponse;
import java.util.UUID;

public interface AppManagerInvitationService {
    public ManagerResponse inviteManager(
            UUID appId, UUID inviterManagerId, InviteManagerRequest request);
}
