package com.company.brehon.service;

import com.company.brehon.dto.InviteManagerRequest;
import com.company.brehon.dto.ManagerResponse;
import java.util.UUID;

public interface AppManagerInvitationService {
    public ManagerResponse inviteManager(
            UUID appId, UUID inviterManagerId, InviteManagerRequest request);
}
