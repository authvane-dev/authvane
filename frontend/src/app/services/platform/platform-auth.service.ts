import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { AuthService, TokenResponse } from '../../core/auth/auth.service';
import { PlatformLoginRequest } from '../../core/api/model/platform-login-request';
import { PlatformSignupRequest } from '../../core/api/model/platform-signup-request';
import { AcceptInvitationRequest } from '../../core/api/model/accept-invitation-request';

@Injectable({
  providedIn: 'root',
})
export class PlatformAuthService {
  private authService = inject(AuthService);

  login(request: PlatformLoginRequest): Observable<TokenResponse> {
    return this.authService.loginPlatform(request);
  }

  signup(request: PlatformSignupRequest): Observable<void> {
    return this.authService.signupPlatform(request);
  }

  forgotPassword(email: string): Observable<void> {
    return this.authService.forgotPassword(email);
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

  logout(): void {
    this.authService.logoutPlatform();
  }
}
