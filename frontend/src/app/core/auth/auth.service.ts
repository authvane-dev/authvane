import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Router } from '@angular/router';
import { Observable, throwError, of } from 'rxjs';
import { map, shareReplay, finalize, tap, catchError } from 'rxjs/operators';
import { SessionStore } from './session-store';

export interface TokenResponse {
  accessToken: string;
  refreshToken: string;
  expiresIn?: number;
  tokenType?: string;
}

@Injectable({
  providedIn: 'root'
})
export class AuthService {
  private http = inject(HttpClient);
  private sessionStore = inject(SessionStore);
  private router = inject(Router);

  // Single-flight refresh observables to prevent concurrent refresh calls
  private platformRefresh$: Observable<string> | null = null;
  private appRefresh$ = new Map<string, Observable<string>>();

  /**
   * Refreshes the platform access token using single-flight deduplication.
   */
  refreshPlatform(): Observable<string> {
    if (this.platformRefresh$) {
      return this.platformRefresh$;
    }

    const refreshToken = this.sessionStore.getPlatformRefreshToken();
    if (!refreshToken) {
      this.sessionStore.clearPlatformSession();
      this.router.navigate(['/platform/login']);
      return throwError(() => new Error('No platform refresh token available'));
    }

    this.platformRefresh$ = this.http
      .post<TokenResponse>('/platform/auth/refresh', { refreshToken })
      .pipe(
        map(res => {
          this.sessionStore.setPlatformSession(res.accessToken, res.refreshToken);
          return res.accessToken;
        }),
        catchError(err => {
          this.sessionStore.clearPlatformSession();
          this.router.navigate(['/platform/login']);
          return throwError(() => err);
        }),
        finalize(() => {
          this.platformRefresh$ = null;
        }),
        shareReplay(1)
      );

    return this.platformRefresh$;
  }

  /**
   * Refreshes the app access token for the given appSlug using single-flight deduplication.
   */
  refreshApp(appSlug: string): Observable<string> {
    const existing = this.appRefresh$.get(appSlug);
    if (existing) {
      return existing;
    }

    const refreshToken = this.sessionStore.getAppRefreshToken(appSlug);
    if (!refreshToken) {
      this.sessionStore.clearAppSession(appSlug);
      this.router.navigate([`/${appSlug}/login`]);
      return throwError(() => new Error(`No refresh token available for app ${appSlug}`));
    }

    const refreshObs = this.http
      .post<TokenResponse>(`/${appSlug}/auth/refresh`, { refreshToken })
      .pipe(
        map(res => {
          this.sessionStore.setAppSession(appSlug, res.accessToken, res.refreshToken);
          return res.accessToken;
        }),
        catchError(err => {
          this.sessionStore.clearAppSession(appSlug);
          this.router.navigate([`/${appSlug}/login`]);
          return throwError(() => err);
        }),
        finalize(() => {
          this.appRefresh$.delete(appSlug);
        }),
        shareReplay(1)
      );

    this.appRefresh$.set(appSlug, refreshObs);
    return refreshObs;
  }

  /**
   * Logs out from the platform session.
   */
  logoutPlatform(): Observable<void> {
    const refreshToken = this.sessionStore.getPlatformRefreshToken();
    this.sessionStore.clearPlatformSession();
    this.router.navigate(['/platform/login']);

    if (refreshToken) {
      return this.http.post<void>('/platform/auth/logout', { refreshToken }).pipe(
        catchError(() => of(void 0))
      );
    }
    return of(void 0);
  }

  /**
   * Logs out from an app session.
   */
  logoutApp(appSlug: string): Observable<void> {
    const refreshToken = this.sessionStore.getAppRefreshToken(appSlug);
    this.sessionStore.clearAppSession(appSlug);
    this.router.navigate([`/${appSlug}/login`]);

    if (refreshToken) {
      return this.http.post<void>(`/${appSlug}/auth/logout`, { refreshToken }).pipe(
        catchError(() => of(void 0))
      );
    }
    return of(void 0);
  }
}
