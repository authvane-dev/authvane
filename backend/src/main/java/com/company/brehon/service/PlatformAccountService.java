package com.company.brehon.service;

import com.company.brehon.dto.AcceptInvitationRequest;

public interface PlatformAccountService {
    public void acceptInvitation(AcceptInvitationRequest request);

    public void verifyEmail(String rawToken);

    public void forgotPassword(String email, String clientIp);

    public void resetPassword(String rawToken, String newPassword);
}
