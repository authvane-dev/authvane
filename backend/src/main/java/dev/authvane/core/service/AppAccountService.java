package dev.authvane.core.service;

import dev.authvane.core.dto.AcceptInvitationRequest;
import dev.authvane.core.dto.AppForgotPasswordRequest;
import dev.authvane.core.dto.PasswordResetConfirmRequest;
import dev.authvane.core.dto.VerifyEmailRequest;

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
