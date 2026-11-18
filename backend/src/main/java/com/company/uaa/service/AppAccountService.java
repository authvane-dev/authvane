package com.company.uaa.service.auth;

import com.company.uaa.dto.auth.AppForgotPasswordRequest;
import com.company.uaa.dto.auth.PasswordResetConfirmRequest;
import com.company.uaa.dto.auth.VerifyEmailRequest;
import com.company.uaa.dto.common.AcceptInvitationRequest;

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
