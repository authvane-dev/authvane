package com.company.uaa.service.mail;

import lombok.Getter;

@Getter
public enum EmailLinkType {
    VERIFY_EMAIL("verify-email"),
    RESET_PASSWORD("reset-password"),
    ACCEPT_INVITATION("accept-invitation"),
    FORGOT_PASSWORD("forgot-password");

    private final String path;

    EmailLinkType(String path) {
        this.path = path;
    }
}
