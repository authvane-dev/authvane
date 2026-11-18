package com.company.uaa.service.token;

import java.util.UUID;

public sealed interface VerificationOwner
        permits VerificationOwner.UserOwner, VerificationOwner.AppManagerOwner {

    record UserOwner(UUID userId) implements VerificationOwner {}

    record AppManagerOwner(UUID appManagerId) implements VerificationOwner {}
}
