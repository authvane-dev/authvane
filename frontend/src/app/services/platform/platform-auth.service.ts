import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { AuthService, TokenResponse } from '../../core/auth/auth.service';
import {
  AcceptInvitationRequest,
  MfaSetupResponse,
  PlatformLoginRequest,
  PlatformMfaVerifyRequest,
  PlatformSignupRequest,
} from '../../core/api/model/models';

@Injectable({
  providedIn: 'root',
})
export class PlatformAuthService {
  private authService = inject(AuthService);

  login(request: PlatformLoginRequest): Observable<TokenResponse> {
    return this.authService.loginPlatform(request);
  }

  setupMfa(mfaToken: string): Observable<MfaSetupResponse> {
    return this.authService.setupPlatformMfa(mfaToken);
  }

  verifyMfa(request: PlatformMfaVerifyRequest): Observable<TokenResponse> {
    return this.authService.verifyPlatformMfa(request);
  }

  signup(request: PlatformSignupRequest): Observable<void> {
    return this.authService.signupPlatform(request);
  }

  forgotPassword(email: string, turnstileToken?: string): Observable<void> {
    return this.authService.forgotPassword(email, turnstileToken);
  }

  resetPassword(token: string, newPassword: string): Observable<void> {
    return this.authService.resetPassword({ token, newPassword });
  }

  verifyEmail(token: string): Observable<void> {
    return this.authService.verifyEmail(token);
  }

  acceptInvitation(request: AcceptInvitationRequest): Observable<void> {
    return this.authService.acceptInvitation(request);
  }

  logout(): Observable<void> {
    return this.authService.logoutPlatform();
  }
}
