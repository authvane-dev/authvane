package com.authvane.core.service;

import com.authvane.core.dto.AcceptInvitationRequest;
import com.authvane.core.dto.AppForgotPasswordRequest;
import com.authvane.core.dto.PasswordResetConfirmRequest;
import com.authvane.core.dto.VerifyEmailRequest;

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
