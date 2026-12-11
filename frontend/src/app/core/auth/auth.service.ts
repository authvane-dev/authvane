import { Injectable, inject } from '@angular/core';
import { Router } from '@angular/router';
import { Observable, firstValueFrom, from, throwError, of } from 'rxjs';
import { map, shareReplay, finalize, tap, catchError } from 'rxjs/operators';
import { SessionStore } from './session-store';
import { AppAuthService, PlatformAuthService, PlatformMFAService } from '../api/api/api';
import {
  AcceptInvitationRequest,
  MfaSetupResponse,
  PasswordResetConfirmRequest,
  PasswordResetRequest,
  PlatformLoginRequest,
  PlatformMfaVerifyRequest,
  PlatformSignupRequest,
  RefreshTokenGrantRequestGrantTypeEnum,
  TokenResponse,
  VerifyEmailRequest,
} from '../api/model/models';
import { consoleClientId } from './console-client';

export type { TokenResponse };

const PLATFORM_REFRESH_LOCK = 'authvane-refresh-platform';
const APP_REFRESH_LOCK_PREFIX = 'authvane-refresh-app:';

@Injectable({
  providedIn: 'root',
})
export class AuthService {
  private sessionStore = inject(SessionStore);
  private router = inject(Router);
  private platformAuthApi = inject(PlatformAuthService);
  private platformMfaApi = inject(PlatformMFAService);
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
   * Platform forced MFA setup during sign-in.
   */
  setupPlatformMfa(mfaToken: string): Observable<MfaSetupResponse> {
    return this.platformMfaApi.setupTotp({ mfaToken });
  }

  /**
   * Platform MFA verification during sign-in.
   */
  verifyPlatformMfa(request: PlatformMfaVerifyRequest): Observable<TokenResponse> {
    return this.platformMfaApi.verify(request).pipe(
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
  forgotPassword(email: string, turnstileToken?: string): Observable<void> {
    return this.platformAuthApi.forgotPassword({
      email,
      ...(turnstileToken ? { turnstileToken } : {}),
    });
  }

  /**
   * Platform Reset Password.
   */
  resetPassword(request: PasswordResetConfirmRequest): Observable<void> {
    return this.platformAuthApi.resetPassword(request);
  }

  /**
   * Refreshes the platform access token. Deduplicated within the tab and serialized across tabs
   * so that two tabs never send the same single-use refresh token.
   */
  refreshPlatform(): Observable<string> {
    if (this.platformRefresh$) {
      return this.platformRefresh$;
    }

    this.platformRefresh$ = this.withRefreshLock(PLATFORM_REFRESH_LOCK, () =>
      this.performPlatformRefresh(),
    ).pipe(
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
   * Refreshes the app access token for the given appSlug. Deduplicated within the tab and
   * serialized across tabs so that two tabs never send the same single-use refresh token.
   */
  refreshApp(appSlug: string): Observable<string> {
    const existing = this.appRefresh$.get(appSlug);
    if (existing) {
      return existing;
    }

    const refreshObs = this.withRefreshLock(`${APP_REFRESH_LOCK_PREFIX}${appSlug}`, () =>
      this.performAppRefresh(appSlug),
    ).pipe(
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

  private performPlatformRefresh(): Observable<string> {
    const refreshToken = this.sessionStore.getPlatformRefreshToken();
    if (!refreshToken) {
      return throwError(() => new Error('No platform refresh token available'));
    }
    return this.platformAuthApi.refresh({ refreshToken }).pipe(
      map((res) => {
        if (res.accessToken && res.refreshToken) {
          this.sessionStore.setPlatformSession(res.accessToken, res.refreshToken);
        }
        return res.accessToken || '';
      }),
    );
  }

  private performAppRefresh(appSlug: string): Observable<string> {
    const refreshToken = this.sessionStore.getAppRefreshToken(appSlug);
    if (!refreshToken) {
      return throwError(() => new Error(`No refresh token available for app ${appSlug}`));
    }
    return this.appAuthApi
      .appToken(appSlug, {
        grantType: RefreshTokenGrantRequestGrantTypeEnum.RefreshToken,
        clientId: consoleClientId(appSlug),
        refreshToken,
      })
      .pipe(
        map((res) => {
          if (res.accessToken && res.refreshToken) {
            this.sessionStore.setAppSession(appSlug, res.accessToken, res.refreshToken);
          }
          return res.accessToken || '';
        }),
      );
  }

  /**
   * Runs the work while holding a cross-tab Web Lock. The refresh token is read inside the work,
   * so every tab uses the token written by the tab that refreshed before it.
   */
  private withRefreshLock<T>(lockName: string, work: () => Observable<T>): Observable<T> {
    const locks = typeof navigator !== 'undefined' ? navigator.locks : undefined;
    if (!locks) {
      return work();
    }
    return from(locks.request(lockName, () => firstValueFrom(work())));
  }
}
