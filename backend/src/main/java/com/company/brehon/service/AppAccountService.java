package com.company.brehon.service;

import com.company.brehon.dto.AcceptInvitationRequest;
import com.company.brehon.dto.AppForgotPasswordRequest;
import com.company.brehon.dto.PasswordResetConfirmRequest;
import com.company.brehon.dto.VerifyEmailRequest;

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
