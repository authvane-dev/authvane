package com.authvane.core.service;

import java.util.UUID;

/** Identifies the owner of an MFA factor or challenge (either an App Manager or an app user). */
public sealed interface MfaOwner permits MfaOwner.AppManagerOwner, MfaOwner.UserOwner {

    record AppManagerOwner(UUID appManagerId) implements MfaOwner {}

    record UserOwner(UUID appId, UUID userId) implements MfaOwner {}
}
