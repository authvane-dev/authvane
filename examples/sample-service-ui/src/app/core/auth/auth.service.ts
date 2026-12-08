import { Injectable, inject, signal, computed } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Router } from '@angular/router';
import { Observable, tap, catchError, map, of, throwError } from 'rxjs';
import { environment } from '../../../environments/environment';
import {
  AppLogoutRequest,
  AppRegisterRequest,
  PasswordGrantRequest,
  RefreshTokenGrantRequest,
  TokenResponse,
  LogoutResponse,
} from './auth.models';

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

  logout(): Observable<void> {
    const storedRefresh = this.getStoredRefreshToken();
    const url = `${environment.uaaBaseUrl}/v1/${environment.appSlug}/auth/logout`;

    const logout$ = storedRefresh
      ? this.http
          .post<LogoutResponse>(url, {
            clientId: environment.clientId,
            refreshToken: storedRefresh,
          } as AppLogoutRequest)
          .pipe(catchError(() => of({ providerLogoutUrl: null })))
      : of({ providerLogoutUrl: null });

    return logout$.pipe(
      tap(() => {
        this.clearSession();
        this.router.navigate(['/login']);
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
