import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { tap } from 'rxjs/operators';
import { AppAuthService } from '../../core/api/api/app-auth.service';
import { MeService } from '../../core/api/api/me.service';
import { AuthService } from '../../core/auth/auth.service';
import { SessionStore } from '../../core/auth/session-store';
import { AppLoginRequest } from '../../core/api/model/app-login-request';
import { TokenResponse } from '../../core/api/model/token-response';
import { AppForgotPasswordRequest } from '../../core/api/model/app-forgot-password-request';
import { PasswordResetConfirmRequest } from '../../core/api/model/password-reset-confirm-request';
import { VerifyEmailRequest } from '../../core/api/model/verify-email-request';
import { AcceptInvitationRequest } from '../../core/api/model/accept-invitation-request';
import type { MeResponse } from '../../core/api/model/me-response';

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

  login(appSlug: string, request: AppLoginRequest): Observable<TokenResponse> {
    return this.appAuthApi.appLogin(appSlug, request).pipe(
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
