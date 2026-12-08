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

export interface AuthorizationCodeGrantRequest {
  grantType: 'authorization_code';
  clientId: string;
  code: string;
  codeVerifier: string;
  redirectUri: string;
}

export type TokenRequest =
  | PasswordGrantRequest
  | RefreshTokenGrantRequest
  | AuthorizationCodeGrantRequest;

export interface IdentityProviderSummary {
  alias: string;
  displayName: string;
  providerType: 'GOOGLE' | 'OIDC';
}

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
