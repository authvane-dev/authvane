import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { tap } from 'rxjs/operators';
import { AppAuthService, MeService } from '../../core/api/api/api';
import { AuthService } from '../../core/auth/auth.service';
import { SessionStore } from '../../core/auth/session-store';
import {
  AcceptInvitationRequest,
  AppForgotPasswordRequest,
  MeResponse,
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
