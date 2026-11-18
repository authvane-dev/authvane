package com.company.uaa.service;

import com.company.uaa.dto.AcceptInvitationRequest;
import com.company.uaa.dto.AppForgotPasswordRequest;
import com.company.uaa.dto.PasswordResetConfirmRequest;
import com.company.uaa.dto.VerifyEmailRequest;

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
