package com.brehon.core.service;

import com.brehon.core.dto.AcceptInvitationRequest;
import com.brehon.core.dto.AppForgotPasswordRequest;
import com.brehon.core.dto.PasswordResetConfirmRequest;
import com.brehon.core.dto.VerifyEmailRequest;

public interface AppAccountService {
    public void forgotPassword(
            String appSlug,
            AppForgotPasswordRequest request,
            String authorizationHeader,
            String originHeader,
            String clientIp);

    public void resetPassword(String appSlug, PasswordResetConfirmRequest request);

    public void acceptInvitation(String appSlug, AcceptInvitationRequest request);

    public void verifyEmail(String appSlug, VerifyEmailRequest request);
}
