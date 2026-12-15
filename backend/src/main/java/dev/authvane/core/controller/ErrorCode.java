package dev.authvane.core.controller;

import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public enum ErrorCode {
    VALIDATION_FAILED(HttpStatus.BAD_REQUEST, "validation_failed", "Validation Failed"),
    NOT_FOUND(HttpStatus.NOT_FOUND, "not_found", "Resource Not Found"),
    CONFLICT(HttpStatus.CONFLICT, "conflict", "Resource Conflict"),
    FORBIDDEN(HttpStatus.FORBIDDEN, "forbidden", "Access Forbidden"),
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "unauthorized", "Unauthorized"),
    INVALID_TOKEN(HttpStatus.BAD_REQUEST, "invalid_token", "Invalid Verification Token"),
    UNSUPPORTED_GRANT_TYPE(
            HttpStatus.BAD_REQUEST, "unsupported_grant_type", "Unsupported Grant Type"),
    INVALID_GRANT(HttpStatus.UNAUTHORIZED, "invalid_grant", "Invalid Grant"),
    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, "invalid_credentials", "Invalid Credentials"),
    ACCOUNT_NOT_VERIFIED(HttpStatus.FORBIDDEN, "account_not_verified", "Account Not Verified"),
    ACCOUNT_DISABLED(HttpStatus.FORBIDDEN, "account_disabled", "Account Disabled"),
    SLUG_TAKEN(HttpStatus.CONFLICT, "slug_taken", "Slug Already Taken"),
    INVALID_SLUG(HttpStatus.BAD_REQUEST, "invalid_slug", "Invalid Slug Format"),
    ALREADY_MEMBER(
            HttpStatus.CONFLICT, "already_member", "User Is Already A Member Of This Application"),
    OWNER_CANNOT_LEAVE(
            HttpStatus.CONFLICT, "owner_cannot_leave", "Primary Owner Cannot Leave Or Be Removed"),
    INVALID_OWNERSHIP_TARGET(
            HttpStatus.CONFLICT,
            "invalid_ownership_target",
            "Invalid Target Manager For Ownership Transfer"),
    BUILT_IN_CLIENT(
            HttpStatus.CONFLICT,
            "built_in_client",
            "Built-in client cannot be modified, disabled, or deleted"),
    INVALID_CLIENT(HttpStatus.UNAUTHORIZED, "invalid_client", "Client authentication failed"),
    ORIGIN_NOT_ALLOWED(
            HttpStatus.FORBIDDEN,
            "origin_not_allowed",
            "Origin header is not in allowed origins list"),
    PERMISSION_OWNED_BY_OTHER_CLIENT(
            HttpStatus.CONFLICT,
            "permission_owned_by_other_client",
            "Permission is registered by another client or manual"),
    PERMISSION_IN_USE(
            HttpStatus.CONFLICT, "permission_in_use", "Permission is in use by roles or templates"),
    PERMISSION_READ_ONLY(
            HttpStatus.CONFLICT,
            "permission_read_only",
            "Code-managed permission cannot be edited or deleted manually"),
    INVALID_PERMISSION(
            HttpStatus.BAD_REQUEST, "invalid_permission", "Invalid or inactive permission"),
    RESERVED_ROLE_NAME(HttpStatus.BAD_REQUEST, "reserved_role_name", "Role name is reserved"),
    INVALID_DEFAULT_ROLE(HttpStatus.BAD_REQUEST, "invalid_default_role", "Invalid default role"),
    TENANT_MUST_BE_INACTIVE(
            HttpStatus.CONFLICT,
            "tenant_must_be_inactive",
            "Tenant must be inactive before deletion"),
    EMAIL_IN_OTHER_TENANT(
            HttpStatus.CONFLICT, "email_in_other_tenant", "Email Belongs To Another Tenant"),
    EMAIL_ALREADY_REGISTERED(
            HttpStatus.CONFLICT,
            "email_already_registered",
            "Email Already Registered In Application"),
    BUILT_IN_ROLE(
            HttpStatus.CONFLICT, "built_in_role", "Built-in role cannot be modified or deleted"),
    TENANT_MANAGER_ROLE_RESTRICTED(
            HttpStatus.FORBIDDEN,
            "tenant_manager_role_restricted",
            "Tenant Manager role cannot be assigned or revoked via this endpoint"),
    SELF_REGISTRATION_DISABLED(
            HttpStatus.FORBIDDEN,
            "self_registration_disabled",
            "Self-registration is disabled for this tenant"),
    PLATFORM_SIGNUP_DISABLED(
            HttpStatus.FORBIDDEN, "platform_signup_disabled", "Platform Signup Disabled"),
    ACCOUNT_EXISTS_USE_PASSWORD(
            HttpStatus.CONFLICT, "account_exists_use_password", "Account Exists With Password"),
    REGISTRATION_REQUIRED(
            HttpStatus.FORBIDDEN,
            "registration_required",
            "Registration Requires Tenant Selection"),
    IDENTITY_PROVIDER_IN_USE(
            HttpStatus.CONFLICT, "identity_provider_in_use", "Identity Provider Is In Use"),
    TURNSTILE_FAILED(HttpStatus.BAD_REQUEST, "turnstile_failed", "Bot Verification Failed"),
    MFA_REQUIRED(HttpStatus.UNAUTHORIZED, "mfa_required", "Multi-Factor Authentication Required"),
    MFA_ENROLLMENT_REQUIRED(
            HttpStatus.UNAUTHORIZED,
            "mfa_enrollment_required",
            "Multi-Factor Authentication Setup Required"),
    INVALID_MFA_CODE(HttpStatus.BAD_REQUEST, "invalid_mfa_code", "Invalid Verification Code"),
    MFA_DISABLED(HttpStatus.FORBIDDEN, "mfa_disabled", "Multi-Factor Authentication Is Disabled"),
    MFA_ALREADY_ENABLED(
            HttpStatus.CONFLICT,
            "mfa_already_enabled",
            "Multi-Factor Authentication Is Already Enabled"),
    MFA_REQUIRED_BY_POLICY(
            HttpStatus.CONFLICT,
            "mfa_required_by_policy",
            "Multi-Factor Authentication Is Required By Policy"),
    INVALID_SCOPE(HttpStatus.BAD_REQUEST, "invalid_scope", "Invalid Scope"),
    INSUFFICIENT_SCOPE(HttpStatus.FORBIDDEN, "insufficient_scope", "Insufficient Scope"),
    UNSUPPORTED_MEDIA_TYPE(
            HttpStatus.UNSUPPORTED_MEDIA_TYPE, "unsupported_media_type", "Unsupported Media Type"),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "internal_error", "Internal Server Error");

    private final HttpStatus httpStatus;
    private final String code;
    private final String title;

    ErrorCode(HttpStatus httpStatus, String code, String title) {
        this.httpStatus = httpStatus;
        this.code = code;
        this.title = title;
    }
}
