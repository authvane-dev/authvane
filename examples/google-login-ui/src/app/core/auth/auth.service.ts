import { Injectable, inject, signal, computed } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Router } from '@angular/router';
import { Observable, tap, catchError, map, of, throwError } from 'rxjs';
import { environment } from '../../../environments/environment';
import {
  AppLogoutRequest,
  AuthorizationCodeGrantRequest,
  DecodedJwt,
  IdentityProviderSummary,
  LogoutResponse,
  RefreshTokenGrantRequest,
  TokenResponse,
} from './auth.models';
import { deriveS256Challenge, generateCodeVerifier, generateRandomState } from './pkce';

function decodeBase64UrlJson(segment: string): Record<string, unknown> {
  const base64 = segment.replace(/-/g, '+').replace(/_/g, '/');
  const padded = base64.padEnd(base64.length + ((4 - (base64.length % 4)) % 4), '=');
  const binary = atob(padded);
  const bytes = Uint8Array.from(binary, (c) => c.charCodeAt(0));
  const json = new TextDecoder().decode(bytes);
  return JSON.parse(json) as Record<string, unknown>;
}

@Injectable({
  providedIn: 'root',
})
export class AuthService {
  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);

  private readonly REFRESH_TOKEN_KEY = `authvane_google_demo_refresh_${environment.appSlug}`;
  private readonly FEDERATED_TX_KEY = `authvane_google_demo_tx_${environment.appSlug}`;

  private readonly currentAccessToken = signal<string | null>(null);
  readonly accessToken = computed(() => this.currentAccessToken());
  readonly isAuthenticated = computed(() => !!this.currentAccessToken());

  readonly decodedJwt = computed<DecodedJwt | null>(() => {
    const raw = this.currentAccessToken();
    if (!raw) return null;
    try {
      const parts = raw.split('.');
      if (parts.length < 2) return null;
      return {
        raw,
        header: decodeBase64UrlJson(parts[0]),
        payload: decodeBase64UrlJson(parts[1]),
      };
    } catch {
      return null;
    }
  });

  listProviders(): Observable<IdentityProviderSummary[]> {
    const url = `${environment.authvaneBaseUrl}/v1/${environment.appSlug}/auth/providers`;
    return this.http.get<IdentityProviderSummary[]>(url, {
      params: { client_id: environment.clientId },
    });
  }

  async startGoogleLogin(providerAlias: string): Promise<void> {
    const state = generateRandomState();
    const verifier = generateCodeVerifier();
    const challenge = await deriveS256Challenge(verifier);
    const redirectUri = `${window.location.origin}/auth/callback`;

    sessionStorage.setItem(
      this.FEDERATED_TX_KEY,
      JSON.stringify({ state, verifier, providerAlias })
    );

    const authorizeUrl = new URL(
      `${environment.authvaneBaseUrl}/v1/${environment.appSlug}/auth/federated/${encodeURIComponent(providerAlias)}/authorize`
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

    const url = `${environment.authvaneBaseUrl}/v1/${environment.appSlug}/auth/token`;
    return this.http.post<TokenResponse>(url, payload).pipe(
      tap((res) => this.saveTokens(res.accessToken, res.refreshToken))
    );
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

    const url = `${environment.authvaneBaseUrl}/v1/${environment.appSlug}/auth/token`;
    return this.http.post<TokenResponse>(url, payload).pipe(
      tap((res) => this.saveTokens(res.accessToken, res.refreshToken)),
      catchError((err) => {
        this.clearSession();
        this.router.navigate(['/login']);
        return throwError(() => err);
      })
    );
  }

  logout(): Observable<void> {
    const storedRefresh = this.getStoredRefreshToken();
    const url = `${environment.authvaneBaseUrl}/v1/${environment.appSlug}/auth/logout`;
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

  getStoredRefreshToken(): string | null {
    return localStorage.getItem(this.REFRESH_TOKEN_KEY);
  }

  clearSession(): void {
    this.currentAccessToken.set(null);
    localStorage.removeItem(this.REFRESH_TOKEN_KEY);
  }

  private saveTokens(accessToken: string, refreshToken?: string): void {
    this.currentAccessToken.set(accessToken);
    if (refreshToken) {
      localStorage.setItem(this.REFRESH_TOKEN_KEY, refreshToken);
    }
  }

  private mapFederatedError(errorCode: string): string {
    switch (errorCode) {
      case 'access_denied':
        return 'Google sign-in was cancelled.';
      case 'email_not_verified':
        return 'Your Google email address is not verified.';
      case 'account_exists_use_password':
        return 'An active password account with this email already exists.';
      case 'registration_required':
        return 'No account exists for this email and no tenant slug was provided.';
      case 'self_registration_disabled':
        return 'Self-registration is disabled for this tenant.';
      case 'account_disabled':
        return 'This account or tenant has been disabled.';
      default:
        return `External sign-in failed (${errorCode}). Please try again.`;
    }
  }
}
