package dev.authvane.core.service;

import dev.authvane.core.dto.InviteManagerRequest;
import dev.authvane.core.dto.ManagerResponse;
import java.util.UUID;

public interface AppManagerInvitationService {
    public ManagerResponse inviteManager(
            UUID appId, UUID inviterManagerId, InviteManagerRequest request);
}
