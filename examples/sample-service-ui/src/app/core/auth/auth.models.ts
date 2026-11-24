export interface TokenResponse {
  accessToken: string;
  refreshToken: string;
  tokenType?: string;
  expiresIn?: number;
}

export interface AppLoginRequest {
  clientId?: string;
  email: string;
  password: string;
}

export interface AppRegisterRequest {
  clientId: string;
  tenantSlug: string;
  email: string;
  password: string;
  firstName?: string;
  lastName?: string;
}

export interface AppRefreshRequest {
  clientId?: string;
  refreshToken: string;
}

export interface AppLogoutRequest {
  clientId?: string;
  refreshToken: string;
}
