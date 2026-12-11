import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { tap } from 'rxjs/operators';
import { AppAuthService, MeService } from '../../core/api/api/api';
import { AuthService } from '../../core/auth/auth.service';
import { SessionStore } from '../../core/auth/session-store';
import { consoleClientId } from '../../core/auth/console-client';
import {
  AcceptInvitationRequest,
  AppForgotPasswordRequest,
  MeResponse,
  MfaOtpGrantRequestGrantTypeEnum,
  MfaRecoveryCodeGrantRequestGrantTypeEnum,
  MfaSetupResponse,
  PasswordGrantRequest,
  PasswordGrantRequestGrantTypeEnum,
  PasswordResetConfirmRequest,
  TokenResponse,
  VerifyEmailRequest,
} from '../../core/api/model/models';

@Injectable({
  providedIn: 'root',
})
export class TenantAuthService {
  private appAuthApi = inject(AppAuthService);
  private meApi = inject(MeService);
  private authService = inject(AuthService);
  private sessionStore = inject(SessionStore);

  getMe(): Observable<MeResponse> {
    return this.meApi.me();
  }

  login(
    appSlug: string,
    request: Omit<PasswordGrantRequest, 'grantType'>,
  ): Observable<TokenResponse> {
    return this.appAuthApi
      .appToken(appSlug, {
        grantType: PasswordGrantRequestGrantTypeEnum.Password,
        ...request,
      })
      .pipe(
      tap((tokens) => {
        if (tokens.accessToken && tokens.refreshToken) {
          this.sessionStore.setAppSession(appSlug, tokens.accessToken, tokens.refreshToken);
        }
      }),
    );
  }

  setupMfa(appSlug: string, mfaToken: string): Observable<MfaSetupResponse> {
    return this.appAuthApi.appMfaTotpSetup(appSlug, {
      clientId: consoleClientId(appSlug),
      mfaToken,
    });
  }

  verifyMfaOtp(appSlug: string, mfaToken: string, code: string): Observable<TokenResponse> {
    return this.appAuthApi
      .appToken(appSlug, {
        grantType: MfaOtpGrantRequestGrantTypeEnum.MfaOtp,
        clientId: consoleClientId(appSlug),
        mfaToken,
        code,
      })
      .pipe(
        tap((tokens) => {
          if (tokens.accessToken && tokens.refreshToken) {
            this.sessionStore.setAppSession(appSlug, tokens.accessToken, tokens.refreshToken);
          }
        }),
      );
  }

  verifyMfaRecoveryCode(
    appSlug: string,
    mfaToken: string,
    recoveryCode: string,
  ): Observable<TokenResponse> {
    return this.appAuthApi
      .appToken(appSlug, {
        grantType: MfaRecoveryCodeGrantRequestGrantTypeEnum.MfaRecoveryCode,
        clientId: consoleClientId(appSlug),
        mfaToken,
        recoveryCode,
      })
      .pipe(
        tap((tokens) => {
          if (tokens.accessToken && tokens.refreshToken) {
            this.sessionStore.setAppSession(appSlug, tokens.accessToken, tokens.refreshToken);
          }
        }),
      );
  }

  logout(appSlug: string): Observable<void> {
    return this.authService.logoutApp(appSlug);
  }

  forgotPassword(appSlug: string, request: AppForgotPasswordRequest): Observable<void> {
    return this.appAuthApi.appForgotPassword(appSlug, request);
  }

  resetPassword(appSlug: string, request: PasswordResetConfirmRequest): Observable<void> {
    return this.appAuthApi.appResetPassword(appSlug, request);
  }

  verifyEmail(appSlug: string, request: VerifyEmailRequest): Observable<void> {
    return this.appAuthApi.appVerifyEmail(appSlug, request);
  }

  acceptInvitation(appSlug: string, request: AcceptInvitationRequest): Observable<void> {
    return this.appAuthApi.appAcceptInvitation(appSlug, request);
  }
}
