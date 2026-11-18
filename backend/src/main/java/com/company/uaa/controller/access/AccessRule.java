package com.company.uaa.controller.access;

public enum AccessRule {
    /** Any authenticated principal. Spring Security already enforces authentication. */
    AUTHENTICATED,
    /** An authenticated App Manager, independent of any app. */
    APP_MANAGER,
    /** An App Manager who is a member of the {appId} app. */
    APP_MEMBER,
    /** The primary owner of the {appId} app. */
    APP_PRIMARY_OWNER,
    /** An App Manager of the {appId} app or a Tenant Manager of the {tenantId} tenant. */
    TENANT_ACCESS,
    /** An App Manager of the {appId} app acting on the {tenantId} tenant. */
    TENANT_APP_MANAGER,
    /** An App Manager of the {appId} app or a Tenant Manager of any tenant in that app. */
    APP_MEMBER_OR_TENANT_MANAGER
}
