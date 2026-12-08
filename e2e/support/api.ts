import { APIRequestContext, APIResponse, expect } from '@playwright/test';
import { API_URL } from './env';

export type HttpMethod = 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE';

export interface TokenPair {
  accessToken: string;
  refreshToken: string;
  tokenType: string;
  expiresIn: number;
  refreshExpiresIn: number;
}

export interface Problem {
  status: number;
  code: string;
  title?: string;
  detail?: string;
  traceId?: string;
  errors?: Record<string, string>;
}

export interface PagedResponse<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  first: boolean;
  last: boolean;
}

export interface ServiceCredentials {
  clientId: string;
  secret: string;
}

export interface PermissionSyncItem {
  name: string;
  group: string;
  description?: string;
}

export interface RequestOptions {
  token?: string;
  basic?: ServiceCredentials;
  origin?: string;
  headers?: Record<string, string>;
  data?: unknown;
  params?: Record<string, string | number | boolean>;
}

export function consoleClientId(appSlug: string): string {
  return `console_${appSlug}`;
}

export async function expectOk(response: APIResponse): Promise<void> {
  expect(response.ok(), `${response.status()} ${response.url()} ${await response.text()}`).toBe(
    true,
  );
}

export async function readJson<T>(response: APIResponse): Promise<T> {
  const text = await response.text();
  expect(response.ok(), `${response.status()} ${response.url()} ${text}`).toBe(true);
  return (text ? JSON.parse(text) : undefined) as T;
}

export async function expectProblem(
  response: APIResponse,
  status: number,
  code?: string,
): Promise<Problem> {
  const text = await response.text();
  expect(response.status(), `${response.url()} ${text}`).toBe(status);
  const body = (text ? JSON.parse(text) : {}) as Problem;
  if (code !== undefined) {
    expect(body.code, text).toBe(code);
  }
  return body;
}

export class BrehonApi {
  constructor(private readonly request: APIRequestContext) {}

  send(method: HttpMethod, path: string, options: RequestOptions = {}): Promise<APIResponse> {
    const headers: Record<string, string> = { ...(options.headers ?? {}) };
    if (options.token) {
      headers['Authorization'] = `Bearer ${options.token}`;
    }
    if (options.basic) {
      const raw = `${options.basic.clientId}:${options.basic.secret}`;
      headers['Authorization'] = `Basic ${Buffer.from(raw).toString('base64')}`;
    }
    if (options.origin) {
      headers['Origin'] = options.origin;
    }
    return this.request.fetch(`${API_URL}${path}`, {
      method,
      headers,
      data: options.data,
      params: options.params,
      failOnStatusCode: false,
    });
  }

  get(path: string, token: string, params?: RequestOptions['params']): Promise<APIResponse> {
    return this.send('GET', path, { token, params });
  }

  post(path: string, token: string, data?: unknown): Promise<APIResponse> {
    return this.send('POST', path, { token, data });
  }

  patch(path: string, token: string, data: unknown): Promise<APIResponse> {
    return this.send('PATCH', path, { token, data });
  }

  put(path: string, token: string, data: unknown): Promise<APIResponse> {
    return this.send('PUT', path, { token, data });
  }

  delete(path: string, token: string): Promise<APIResponse> {
    return this.send('DELETE', path, { token });
  }

  platformSignup(data: {
    email: string;
    password: string;
    firstName: string;
    lastName: string;
    appName: string;
    appSlug: string;
  }): Promise<APIResponse> {
    return this.send('POST', '/v1/platform/auth/signup', { data });
  }

  platformVerifyEmail(token: string): Promise<APIResponse> {
    return this.send('POST', '/v1/platform/auth/verify-email', { data: { token } });
  }

  platformLogin(email: string, password: string): Promise<APIResponse> {
    return this.send('POST', '/v1/platform/auth/login', { data: { email, password } });
  }

  platformRefresh(refreshToken: string): Promise<APIResponse> {
    return this.send('POST', '/v1/platform/auth/refresh', { data: { refreshToken } });
  }

  platformLogout(refreshToken: string): Promise<APIResponse> {
    return this.send('POST', '/v1/platform/auth/logout', { data: { refreshToken } });
  }

  platformForgotPassword(email: string): Promise<APIResponse> {
    return this.send('POST', '/v1/platform/auth/password/forgot', { data: { email } });
  }

  platformResetPassword(token: string, newPassword: string): Promise<APIResponse> {
    return this.send('POST', '/v1/platform/auth/password/reset', { data: { token, newPassword } });
  }

  platformAcceptInvitation(data: {
    token: string;
    password: string;
    firstName: string;
    lastName: string;
  }): Promise<APIResponse> {
    return this.send('POST', '/v1/platform/auth/invitation/accept', { data });
  }

  appRegister(
    appSlug: string,
    data: {
      clientId: string;
      tenantSlug: string;
      email: string;
      password: string;
      firstName?: string;
      lastName?: string;
    },
  ): Promise<APIResponse> {
    return this.send('POST', `/v1/${appSlug}/auth/register`, { data });
  }

  appVerifyEmail(appSlug: string, token: string): Promise<APIResponse> {
    return this.send('POST', `/v1/${appSlug}/auth/verify-email`, { data: { token } });
  }

  appLogin(
    appSlug: string,
    data: { clientId: string; email: string; password: string },
    origin?: string,
  ): Promise<APIResponse> {
    return this.send('POST', `/v1/${appSlug}/auth/token`, {
      data: { grantType: 'password', ...data },
      origin,
    });
  }

  appRefresh(appSlug: string, clientId: string, refreshToken: string): Promise<APIResponse> {
    return this.send('POST', `/v1/${appSlug}/auth/token`, {
      data: { grantType: 'refresh_token', clientId, refreshToken },
    });
  }

  appLogout(
    appSlug: string,
    clientId: string,
    refreshToken: string,
    postLogoutRedirectUri?: string,
  ): Promise<APIResponse> {
    return this.send('POST', `/v1/${appSlug}/auth/logout`, {
      data: {
        clientId,
        refreshToken,
        ...(postLogoutRedirectUri ? { postLogoutRedirectUri } : {}),
      },
    });
  }

  appForgotPassword(appSlug: string, clientId: string, email: string): Promise<APIResponse> {
    return this.send('POST', `/v1/${appSlug}/auth/password/forgot`, {
      data: { clientId, email },
    });
  }

  appResetPassword(appSlug: string, token: string, newPassword: string): Promise<APIResponse> {
    return this.send('POST', `/v1/${appSlug}/auth/password/reset`, {
      data: { token, newPassword },
    });
  }

  appAcceptInvitation(
    appSlug: string,
    data: { token: string; password: string; firstName: string; lastName: string },
  ): Promise<APIResponse> {
    return this.send('POST', `/v1/${appSlug}/auth/invitation/accept`, { data });
  }

  syncPermissions(
    appSlug: string,
    credentials: ServiceCredentials | undefined,
    items: PermissionSyncItem[],
  ): Promise<APIResponse> {
    return this.send('PUT', `/v1/${appSlug}/service/permissions`, {
      basic: credentials,
      data: items,
    });
  }

  rolePermissions(
    appSlug: string,
    credentials: ServiceCredentials,
    roleIds: string[],
    ifNoneMatch?: string,
  ): Promise<APIResponse> {
    return this.send(
      'GET',
      `/v1/${appSlug}/service/role-permissions?roleIds=${roleIds.join(',')}`,
      { basic: credentials, headers: ifNoneMatch ? { 'If-None-Match': ifNoneMatch } : {} },
    );
  }

  jwks(issuerPath: string): Promise<APIResponse> {
    return this.send('GET', `/${issuerPath}/.well-known/jwks.json`);
  }
}
