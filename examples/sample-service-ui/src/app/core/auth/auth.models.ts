export interface TokenResponse {
  accessToken: string;
  refreshToken: string;
  tokenType?: string;
  expiresIn?: number;
}

export interface PasswordGrantRequest {
  grantType: 'password';
  clientId?: string;
  email: string;
  password: string;
}

export interface RefreshTokenGrantRequest {
  grantType: 'refresh_token';
  clientId?: string;
  refreshToken: string;
}

export type TokenRequest = PasswordGrantRequest | RefreshTokenGrantRequest;

export interface AppRegisterRequest {
  clientId: string;
  tenantSlug: string;
  email: string;
  password: string;
  firstName?: string;
  lastName?: string;
}

export interface AppLogoutRequest {
  clientId?: string;
  refreshToken: string;
  postLogoutRedirectUri?: string;
}

export interface LogoutResponse {
  providerLogoutUrl?: string | null;
}
