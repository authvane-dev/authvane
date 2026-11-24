package com.authvane.core.service;

import com.authvane.core.dto.InviteManagerRequest;
import com.authvane.core.dto.ManagerResponse;
import java.util.UUID;

public interface AppManagerInvitationService {
    public ManagerResponse inviteManager(
            UUID appId, UUID inviterManagerId, InviteManagerRequest request);
}
