package com.company.brehon.service;

import com.company.brehon.model.User;
import java.util.Collection;
import java.util.UUID;

public interface UserInvitationService {
    public User inviteNewUser(
            UUID appId,
            UUID tenantId,
            String email,
            String firstName,
            String lastName,
            Collection<UUID> roleIds);

    public void resendInvitation(UUID userId);
}
