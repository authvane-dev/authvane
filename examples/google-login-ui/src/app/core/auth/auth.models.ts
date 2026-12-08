export interface TokenResponse {
  accessToken: string;
  refreshToken: string;
  tokenType?: string;
  expiresIn?: number;
  refreshExpiresIn?: number;
}

export interface AuthorizationCodeGrantRequest {
  grantType: 'authorization_code';
  clientId: string;
  code: string;
  codeVerifier: string;
  redirectUri: string;
}

export interface RefreshTokenGrantRequest {
  grantType: 'refresh_token';
  clientId: string;
  refreshToken: string;
}

export interface AppLogoutRequest {
  clientId: string;
  refreshToken: string;
  postLogoutRedirectUri?: string;
}

export interface LogoutResponse {
  providerLogoutUrl?: string | null;
}

export interface IdentityProviderSummary {
  alias: string;
  displayName: string;
  providerType: 'GOOGLE' | 'OIDC';
}

export interface DecodedJwt {
  raw: string;
  header: Record<string, unknown>;
  payload: Record<string, unknown>;
}
