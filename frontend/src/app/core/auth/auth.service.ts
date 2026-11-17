import { Injectable, inject } from '@angular/core';
import { Router } from '@angular/router';
import { Observable, throwError, of } from 'rxjs';
import { map, shareReplay, finalize, tap, catchError } from 'rxjs/operators';
import { SessionStore } from './session-store';
import { AppAuthService, PlatformAuthService } from '../api/api/api';
import {
  AcceptInvitationRequest,
  PasswordResetConfirmRequest,
  PasswordResetRequest,
  PlatformLoginRequest,
  PlatformSignupRequest,
  TokenResponse,
  VerifyEmailRequest,
} from '../api/model/models';
import { consoleClientId } from './console-client';

export type { TokenResponse };

@Injectable({
  providedIn: 'root',
})
export class AuthService {
  private sessionStore = inject(SessionStore);
  private router = inject(Router);
  private platformAuthApi = inject(PlatformAuthService);
  private appAuthApi = inject(AppAuthService);

  // Single-flight refresh observables to prevent concurrent refresh calls
  private platformRefresh$: Observable<string> | null = null;
  private appRefresh$ = new Map<string, Observable<string>>();

  /**
   * Platform Login.
   */
  loginPlatform(request: PlatformLoginRequest): Observable<TokenResponse> {
    return this.platformAuthApi.login(request).pipe(
      tap((res) => {
        if (res.accessToken && res.refreshToken) {
          this.sessionStore.setPlatformSession(res.accessToken, res.refreshToken);
        }
      }),
    );
  }

  /**
   * Platform Signup.
   */
  signupPlatform(request: PlatformSignupRequest): Observable<void> {
    return this.platformAuthApi.signup(request);
  }

  /**
   * Platform Verify Email.
   */
  verifyEmail(token: string): Observable<void> {
    return this.platformAuthApi.verifyEmail({ token });
  }

  /**
   * Platform Accept Invitation.
   */
  acceptInvitation(request: AcceptInvitationRequest): Observable<void> {
    return this.platformAuthApi.acceptInvitation(request);
  }

  /**
   * Platform Forgot Password.
   */
  forgotPassword(email: string): Observable<void> {
    return this.platformAuthApi.forgotPassword({ email });
  }

  /**
   * Platform Reset Password.
   */
  resetPassword(request: PasswordResetConfirmRequest): Observable<void> {
    return this.platformAuthApi.resetPassword(request);
  }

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

    this.platformRefresh$ = this.platformAuthApi.refresh({ refreshToken }).pipe(
      map((res) => {
        if (res.accessToken && res.refreshToken) {
          this.sessionStore.setPlatformSession(res.accessToken, res.refreshToken);
        }
        return res.accessToken || '';
      }),
      catchError((err) => {
        this.sessionStore.clearPlatformSession();
        this.router.navigate(['/platform/login']);
        return throwError(() => err);
      }),
      finalize(() => {
        this.platformRefresh$ = null;
      }),
      shareReplay(1),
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

    const refreshObs = this.appAuthApi
      .appRefresh(appSlug, { clientId: consoleClientId(appSlug), refreshToken })
      .pipe(
        map((res) => {
          if (res.accessToken && res.refreshToken) {
            this.sessionStore.setAppSession(appSlug, res.accessToken, res.refreshToken);
          }
          return res.accessToken || '';
        }),
        catchError((err) => {
          this.sessionStore.clearAppSession(appSlug);
          this.router.navigate([`/${appSlug}/login`]);
          return throwError(() => err);
        }),
        finalize(() => {
          this.appRefresh$.delete(appSlug);
        }),
        shareReplay(1),
      );

    this.appRefresh$.set(appSlug, refreshObs);
    return refreshObs;
  }

  /**
   * Logs out from the platform session.
   */
  logoutPlatform(): Observable<void> {
    const refreshToken = this.sessionStore.getPlatformRefreshToken();
    const request$ = refreshToken
      ? this.platformAuthApi.logout({ refreshToken }).pipe(catchError(() => of(void 0)))
      : of(void 0);
    return request$.pipe(
      map(() => void 0),
      finalize(() => {
        this.sessionStore.clearPlatformSession();
        this.router.navigate(['/platform/login']);
      }),
    );
  }

  /**
   * Logs out from an app session.
   */
  logoutApp(appSlug: string): Observable<void> {
    const refreshToken = this.sessionStore.getAppRefreshToken(appSlug);
    const request$ = refreshToken
      ? this.appAuthApi
          .appLogout(appSlug, { clientId: consoleClientId(appSlug), refreshToken })
          .pipe(catchError(() => of(void 0)))
      : of(void 0);
    return request$.pipe(
      map(() => void 0),
      finalize(() => {
        this.sessionStore.clearAppSession(appSlug);
        this.router.navigate([`/${appSlug}/login`]);
      }),
    );
  }
}
