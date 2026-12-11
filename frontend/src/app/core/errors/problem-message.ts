import { HttpErrorResponse } from '@angular/common/http';

export const PROBLEM_MESSAGES: Readonly<Record<string, string>> = {
  validation_failed: 'Some fields are invalid. Please check the form and try again.',
  not_found: 'The requested resource was not found.',
  conflict: 'The request conflicts with the current state of the resource.',
  forbidden: 'You do not have permission to perform this action.',
  unauthorized: 'Your session has expired. Please sign in again.',
  invalid_token: 'This link is invalid or has expired. Please request a new one.',
  invalid_grant: 'Your session has expired. Please sign in again.',
  invalid_credentials: 'The email or password is incorrect.',
  account_not_verified: 'Your email address is not verified yet. Please check your inbox.',
  account_disabled: 'This account has been disabled. Please contact your administrator.',
  slug_taken: 'This slug is already taken. Please choose another one.',
  invalid_slug:
    'The slug may only contain lowercase letters, digits and single hyphens (3 to 63 characters).',
  already_member: 'This person is already a member of the application.',
  owner_cannot_leave: 'The primary owner cannot leave or be removed. Transfer ownership first.',
  invalid_ownership_target:
    'Ownership can only be transferred to an active member of the application.',
  built_in_client: 'Built-in clients cannot be modified, disabled or deleted.',
  invalid_client: 'Client authentication failed.',
  origin_not_allowed: 'This origin is not allowed for the client.',
  permission_owned_by_other_client: 'This permission is managed by another client.',
  permission_in_use:
    'This permission is assigned to roles or role templates. Remove it from them first.',
  permission_read_only: 'Code-managed permissions cannot be edited or deleted.',
  invalid_permission: 'One or more selected permissions are invalid or deprecated.',
  reserved_role_name: 'This role name is reserved.',
  invalid_default_role: 'The selected default role is not valid for this tenant.',
  tenant_must_be_inactive: 'Disable the tenant before deleting it.',
  email_in_other_tenant: 'This email address belongs to a user in another tenant.',
  email_already_registered: 'This email address is already registered in the application.',
  built_in_role: 'Built-in roles cannot be renamed or deleted.',
  tenant_manager_role_restricted: 'The Tenant Manager role can only be managed by an App Manager.',
  self_registration_disabled: 'Self-registration is disabled for this tenant.',
  identity_provider_in_use:
    'This identity provider has linked users. Remove or migrate linked users before deleting it.',
  invalid_mfa_code: "That code didn't work. Try again.",
  mfa_disabled: 'Two-step verification is disabled.',
  mfa_already_enabled: 'Two-step verification is already turned on.',
  mfa_required_by_policy: 'Your organization requires two-step verification.',
  internal_error: 'An unexpected server error occurred. Please try again later.',
};

const NETWORK_ERROR_MESSAGE = 'Cannot reach the server. Please check your connection.';
const DEFAULT_MESSAGE = 'An unexpected error occurred. Please try again.';
const TOO_MANY_REQUESTS_MESSAGE = 'Too many requests. Please try again later.';

export function problemCode(error: unknown): string | null {
  if (error instanceof HttpErrorResponse && error.error && typeof error.error.code === 'string') {
    return error.error.code;
  }
  return null;
}

export function problemMessage(error: unknown, fallback: string = DEFAULT_MESSAGE): string {
  if (!(error instanceof HttpErrorResponse)) {
    return fallback;
  }
  if (error.status === 0) {
    return NETWORK_ERROR_MESSAGE;
  }
  if (error.status === 429) {
    const retryAfter = error.headers?.get('Retry-After');
    return retryAfter
      ? `Too many requests. Please try again in ${retryAfter} seconds.`
      : TOO_MANY_REQUESTS_MESSAGE;
  }
  const code = problemCode(error);
  if (code && PROBLEM_MESSAGES[code]) {
    return PROBLEM_MESSAGES[code];
  }
  return fallback;
}

export function problemFieldErrors(error: unknown): Record<string, string> {
  if (
    error instanceof HttpErrorResponse &&
    error.error &&
    error.error.code === 'validation_failed' &&
    error.error.errors &&
    typeof error.error.errors === 'object'
  ) {
    return error.error.errors as Record<string, string>;
  }
  return {};
}
