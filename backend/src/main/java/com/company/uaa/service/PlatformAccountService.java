package com.company.uaa.service;

import com.company.uaa.dto.AcceptInvitationRequest;

public interface PlatformAccountService {
    public void acceptInvitation(AcceptInvitationRequest request);

    public void verifyEmail(String rawToken);

    public void forgotPassword(String email, String clientIp);

    public void resetPassword(String rawToken, String newPassword);
}
