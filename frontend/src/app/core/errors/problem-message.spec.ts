import { HttpErrorResponse, HttpHeaders } from '@angular/common/http';
import {
  PROBLEM_MESSAGES,
  problemCode,
  problemFieldErrors,
  problemMessage,
} from './problem-message';

describe('problem-message', () => {
  const EXPECTED_CODES = [
    'validation_failed',
    'not_found',
    'conflict',
    'forbidden',
    'unauthorized',
    'invalid_token',
    'invalid_grant',
    'invalid_credentials',
    'account_not_verified',
    'account_disabled',
    'slug_taken',
    'invalid_slug',
    'already_member',
    'owner_cannot_leave',
    'invalid_ownership_target',
    'built_in_client',
    'invalid_client',
    'origin_not_allowed',
    'permission_owned_by_other_client',
    'permission_in_use',
    'permission_read_only',
    'invalid_permission',
    'reserved_role_name',
    'invalid_default_role',
    'tenant_must_be_inactive',
    'email_in_other_tenant',
    'email_already_registered',
    'built_in_role',
    'tenant_manager_role_restricted',
    'self_registration_disabled',
    'internal_error',
  ];

  it('1. has a non-empty value in PROBLEM_MESSAGES for each of the 31 codes', () => {
    expect(EXPECTED_CODES.length).toBe(31);
    for (const code of EXPECTED_CODES) {
      const msg = PROBLEM_MESSAGES[code];
      expect(msg, `Expected message for code "${code}" to be defined`).toBeDefined();
      expect(
        msg.trim().length,
        `Expected message for code "${code}" to be non-empty`,
      ).toBeGreaterThan(0);
    }
  });

  it('2. returns network error message when status = 0', () => {
    const error = new HttpErrorResponse({ status: 0, statusText: 'Unknown Error' });
    const msg = problemMessage(error);
    expect(msg).toBe('Cannot reach the server. Please check your connection.');
  });

  it('3. returns "Too many requests. Please try again in 30 seconds." for status 429 with Retry-After: 30 header', () => {
    const headers = new HttpHeaders({ 'Retry-After': '30' });
    const error = new HttpErrorResponse({ status: 429, headers });
    const msg = problemMessage(error);
    expect(msg).toBe('Too many requests. Please try again in 30 seconds.');
  });

  it('3b. returns "Too many requests. Please try again later." for status 429 without Retry-After header', () => {
    const error = new HttpErrorResponse({ status: 429 });
    const msg = problemMessage(error);
    expect(msg).toBe('Too many requests. Please try again later.');
  });

  it('4. returns provided fallback value for unknown code', () => {
    const error = new HttpErrorResponse({
      status: 400,
      error: { code: 'some_unknown_code' },
    });
    const msg = problemMessage(error, 'Custom fallback message');
    expect(msg).toBe('Custom fallback message');
  });

  it('5. returns field errors map for validation_failed response with problemFieldErrors', () => {
    const error = new HttpErrorResponse({
      status: 400,
      error: {
        code: 'validation_failed',
        errors: {
          email: 'Invalid email address',
          name: 'Name is required',
        },
      },
    });

    const fieldErrors = problemFieldErrors(error);
    expect(fieldErrors).toEqual({
      email: 'Invalid email address',
      name: 'Name is required',
    });
  });
});
