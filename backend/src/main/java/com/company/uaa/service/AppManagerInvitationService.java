package com.company.uaa.service;

import com.company.uaa.dto.InviteManagerRequest;
import com.company.uaa.dto.ManagerResponse;
import java.util.UUID;

public interface AppManagerInvitationService {
    public ManagerResponse inviteManager(
            UUID appId, UUID inviterManagerId, InviteManagerRequest request);
}
