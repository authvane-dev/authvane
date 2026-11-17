package com.company.uaa.service.platform;

import com.company.uaa.dto.common.AcceptInvitationRequest;

public interface PlatformAccountService {
    public void acceptInvitation(com.company.uaa.dto.common.AcceptInvitationRequest request);
    public void verifyEmail(String rawToken);
    public void forgotPassword(String email, String clientIp);
    public void resetPassword(String rawToken, String newPassword);
}
