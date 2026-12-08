import { Injectable, inject, signal, computed } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Router } from '@angular/router';
import { Observable, tap, catchError, map, of, throwError } from 'rxjs';
import { environment } from '../../../environments/environment';
import {
  AppLogoutRequest,
  AppRegisterRequest,
  AuthorizationCodeGrantRequest,
  IdentityProviderSummary,
  PasswordGrantRequest,
  RefreshTokenGrantRequest,
  TokenResponse,
  LogoutResponse,
} from './auth.models';
import { deriveS256Challenge, generateCodeVerifier, generateRandomState } from './pkce';

export interface DecodedToken {
  sub?: string;
  tenant_id?: string;
  scope?: string | string[];
  exp?: number;
  [key: string]: any;
}

@Injectable({
  providedIn: 'root',
})
export class AuthService {
  private http = inject(HttpClient);
  private router = inject(Router);

  private readonly REFRESH_TOKEN_KEY = `authvane_sample_refresh_token_${environment.appSlug}`;
  private readonly FEDERATED_TX_KEY = `authvane_sample_federated_tx_${environment.appSlug}`;

  private currentAccessToken = signal<string | null>(null);
  readonly accessToken = computed(() => this.currentAccessToken());
  readonly isAuthenticated = computed(() => !!this.currentAccessToken());

  get currentUser(): DecodedToken | null {
    const token = this.currentAccessToken();
    if (!token) return null;
    try {
      const base64Url = token.split('.')[1];
      const base64 = base64Url.replace(/-/g, '+').replace(/_/g, '/');
      const jsonPayload = decodeURIComponent(
        atob(base64)
          .split('')
          .map((c) => '%' + ('00' + c.charCodeAt(0).toString(16)).slice(-2))
          .join('')
      );
      return JSON.parse(jsonPayload);
    } catch {
      return null;
    }
  }

  login(credentials: { email: string; password: string }): Observable<TokenResponse> {
    const payload: PasswordGrantRequest = {
      grantType: 'password',
      clientId: environment.clientId,
      email: credentials.email,
      password: credentials.password,
    };

    const url = `${environment.uaaBaseUrl}/v1/${environment.appSlug}/auth/token`;
    return this.http.post<TokenResponse>(url, payload).pipe(
      tap((res) => {
        this.saveTokens(res.accessToken, res.refreshToken);
      })
    );
  }

  register(data: { email: string; password: string; firstName?: string; lastName?: string }): Observable<void> {
    const payload: AppRegisterRequest = {
      clientId: environment.clientId,
      tenantSlug: environment.tenantSlug,
      email: data.email,
      password: data.password,
      firstName: data.firstName || '',
      lastName: data.lastName || '',
    };

    const url = `${environment.uaaBaseUrl}/v1/${environment.appSlug}/auth/register`;
    return this.http.post<void>(url, payload);
  }

  refreshToken(): Observable<TokenResponse> {
    const storedRefresh = this.getStoredRefreshToken();
    if (!storedRefresh) {
      this.clearSession();
      return throwError(() => new Error('No refresh token available'));
    }

    const payload: RefreshTokenGrantRequest = {
      grantType: 'refresh_token',
      clientId: environment.clientId,
      refreshToken: storedRefresh,
    };

    const url = `${environment.uaaBaseUrl}/v1/${environment.appSlug}/auth/token`;
    return this.http.post<TokenResponse>(url, payload).pipe(
      tap((res) => {
        this.saveTokens(res.accessToken, res.refreshToken);
      }),
      catchError((err) => {
        this.clearSession();
        this.router.navigate(['/login']);
        return throwError(() => err);
      })
    );
  }

  listProviders(): Observable<IdentityProviderSummary[]> {
    const url = `${environment.uaaBaseUrl}/v1/${environment.appSlug}/auth/providers`;
    return this.http.get<IdentityProviderSummary[]>(url, {
      params: { client_id: environment.clientId },
    });
  }

  async startFederatedLogin(providerAlias: string): Promise<void> {
    const state = generateRandomState();
    const verifier = generateCodeVerifier();
    const challenge = await deriveS256Challenge(verifier);
    const redirectUri = `${window.location.origin}/auth/callback`;

    sessionStorage.setItem(
      this.FEDERATED_TX_KEY,
      JSON.stringify({ state, verifier, providerAlias })
    );

    const authorizeUrl = new URL(
      `${environment.uaaBaseUrl}/v1/${environment.appSlug}/auth/federated/${encodeURIComponent(providerAlias)}/authorize`
    );
    authorizeUrl.searchParams.set('client_id', environment.clientId);
    authorizeUrl.searchParams.set('redirect_uri', redirectUri);
    authorizeUrl.searchParams.set('code_challenge', challenge);
    authorizeUrl.searchParams.set('code_challenge_method', 'S256');
    authorizeUrl.searchParams.set('state', state);
    if (environment.tenantSlug) {
      authorizeUrl.searchParams.set('tenant_slug', environment.tenantSlug);
    }

    window.location.assign(authorizeUrl.toString());
  }

  completeFederatedLogin(params: {
    code?: string | null;
    state?: string | null;
    error?: string | null;
  }): Observable<TokenResponse> {
    const rawStored = sessionStorage.getItem(this.FEDERATED_TX_KEY);
    sessionStorage.removeItem(this.FEDERATED_TX_KEY);

    if (params.error) {
      return throwError(() => new Error(this.mapFederatedError(params.error!)));
    }

    let stored: { state: string; verifier: string } | null = null;
    if (rawStored) {
      try {
        stored = JSON.parse(rawStored);
      } catch {
        stored = null;
      }
    }

    if (!params.code || !params.state || !stored || stored.state !== params.state) {
      return throwError(
        () => new Error('Sign-in state mismatch or session expired. Please try again.')
      );
    }

    const payload: AuthorizationCodeGrantRequest = {
      grantType: 'authorization_code',
      clientId: environment.clientId,
      code: params.code,
      codeVerifier: stored.verifier,
      redirectUri: `${window.location.origin}/auth/callback`,
    };

    const url = `${environment.uaaBaseUrl}/v1/${environment.appSlug}/auth/token`;
    return this.http.post<TokenResponse>(url, payload).pipe(
      tap((res) => {
        this.saveTokens(res.accessToken, res.refreshToken);
      })
    );
  }

  private mapFederatedError(errorCode: string): string {
    switch (errorCode) {
      case 'access_denied':
        return 'Sign-in was cancelled at the external provider.';
      case 'email_not_verified':
        return 'Your email address is not verified at the identity provider.';
      case 'account_exists_use_password':
        return 'An active account with this email already exists. Please sign in with your password.';
      case 'self_registration_disabled':
        return 'Self-registration is disabled for this tenant.';
      case 'account_disabled':
        return 'This account has been disabled.';
      default:
        return 'External sign-in could not be completed. Please try again.';
    }
  }

  logout(): Observable<void> {
    const storedRefresh = this.getStoredRefreshToken();
    const url = `${environment.uaaBaseUrl}/v1/${environment.appSlug}/auth/logout`;
    const postLogoutRedirectUri = `${window.location.origin}/login`;

    const logout$ = storedRefresh
      ? this.http
          .post<LogoutResponse>(url, {
            clientId: environment.clientId,
            refreshToken: storedRefresh,
            postLogoutRedirectUri,
          } as AppLogoutRequest)
          .pipe(catchError(() => of({ providerLogoutUrl: null })))
      : of({ providerLogoutUrl: null });

    return logout$.pipe(
      tap((res) => {
        this.clearSession();
        if (res?.providerLogoutUrl) {
          window.location.assign(res.providerLogoutUrl);
        } else {
          this.router.navigate(['/login']);
        }
      }),
      map(() => void 0)
    );
  }

  private saveTokens(accessToken: string, refreshToken?: string): void {
    this.currentAccessToken.set(accessToken);
    if (refreshToken) {
      try {
        localStorage.setItem(this.REFRESH_TOKEN_KEY, refreshToken);
      } catch {
        // Storage failover
      }
    }
  }

  getStoredRefreshToken(): string | null {
    try {
      return localStorage.getItem(this.REFRESH_TOKEN_KEY);
    } catch {
      return null;
    }
  }

  clearSession(): void {
    this.currentAccessToken.set(null);
    try {
      localStorage.removeItem(this.REFRESH_TOKEN_KEY);
    } catch {
      // Storage failover
    }
  }
}
