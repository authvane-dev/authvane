import { Component, inject, signal, viewChild } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink, ActivatedRoute } from '@angular/router';
import { PlatformAuthService } from '../../../../services/platform';
import { problemCode, problemMessage } from '../../../../core/errors/problem-message';
import { environment, getTurnstileSiteKey } from '../../../../../environments/environment';
import { TurnstileComponent } from '../../../../shared/turnstile/turnstile.component';
import {
  MfaCodeInputComponent,
  MfaCodeSubmission,
} from '../../../../shared/mfa/mfa-code-input.component';
import {
  AlertComponent,
  ButtonDirective,
  InputDirective,
  LabelDirective,
  FormFieldComponent,
  PasswordToggleComponent,
  SpinnerComponent,
} from '../../../../shared/ui';

@Component({
  selector: 'app-platform-login',
  standalone: true,
  imports: [
    ReactiveFormsModule,
    RouterLink,
    AlertComponent,
    ButtonDirective,
    InputDirective,
    LabelDirective,
    FormFieldComponent,
    PasswordToggleComponent,
    SpinnerComponent,
    TurnstileComponent,
    MfaCodeInputComponent,
  ],
  templateUrl: './platform-login.component.html',
})
export class PlatformLoginComponent {
  private fb = inject(FormBuilder);
  private authService = inject(PlatformAuthService);
  private router = inject(Router);
  private route = inject(ActivatedRoute);

  loading = signal(false);
  errorMessage = signal<string | null>(null);
  notVerifiedWarning = signal(false);
  turnstileToken = signal<string | null>(null);
  turnstileError = signal<string | null>(null);
  readonly turnstileEnabled = () => getTurnstileSiteKey().length > 0;
  protected get platformSignupEnabled(): boolean {
    return environment.platformSignupEnabled;
  }
  private readonly turnstile = viewChild(TurnstileComponent);

  mfaToken = signal<string | null>(null);
  mfaDigits = signal<number>(6);
  mfaLoading = signal(false);
  mfaError = signal<string | null>(null);

  loginForm = this.fb.group({
    email: ['', [Validators.required, Validators.email]],
    password: ['', [Validators.required]],
  });

  constructor() {
    const expired = this.route.snapshot.queryParams['mfaExpired'];
    if (expired === '1') {
      this.errorMessage.set('Your sign-in expired. Sign in again.');
    }
  }

  onSubmit(): void {
    if (this.loginForm.invalid || (this.turnstileEnabled() && !this.turnstileToken())) {
      return;
    }

    this.loading.set(true);
    this.errorMessage.set(null);
    this.notVerifiedWarning.set(false);

    const email = this.loginForm.value.email!;
    const password = this.loginForm.value.password!;
    const turnstileToken = this.turnstileToken() || undefined;

    this.authService
      .login({ email, password, ...(turnstileToken ? { turnstileToken } : {}) })
      .subscribe({
        next: () => {
          this.loading.set(false);
          this.navigateAfterLogin();
        },
        error: (err) => {
          this.loading.set(false);
          this.turnstile()?.reset();
          const code = problemCode(err);
          if (code === 'mfa_required') {
            const body = err?.error ?? {};
            this.mfaToken.set(body.mfaToken ?? null);
            this.mfaDigits.set(typeof body.digits === 'number' ? body.digits : 6);
            this.mfaError.set(null);
          } else if (code === 'mfa_enrollment_required') {
            const body = err?.error ?? {};
            const returnUrl = this.route.snapshot.queryParams['returnUrl'];
            this.router.navigate(['/platform/mfa-setup'], {
              state: {
                mfaToken: body.mfaToken,
                digits: typeof body.digits === 'number' ? body.digits : 6,
                returnUrl,
              },
            });
          } else if (code === 'account_not_verified') {
            this.notVerifiedWarning.set(true);
          } else {
            this.errorMessage.set(problemMessage(err, 'Invalid email or password.'));
          }
        },
      });
  }

  onMfaSubmit(submission: MfaCodeSubmission): void {
    const token = this.mfaToken();
    if (!token) {
      return;
    }
    this.mfaLoading.set(true);
    this.mfaError.set(null);

    const payload =
      submission.mode === 'totp'
        ? { mfaToken: token, code: submission.value }
        : { mfaToken: token, recoveryCode: submission.value };

    this.authService.verifyMfa(payload).subscribe({
      next: () => {
        this.mfaLoading.set(false);
        this.navigateAfterLogin();
      },
      error: (err) => {
        this.mfaLoading.set(false);
        const code = problemCode(err);
        if (code === 'invalid_mfa_code') {
          this.mfaError.set("That code didn't work. Try again.");
        } else if (code === 'invalid_grant') {
          this.mfaToken.set(null);
          this.mfaError.set(null);
          this.errorMessage.set('Your sign-in expired. Sign in again.');
        } else {
          this.mfaError.set(problemMessage(err, "That code didn't work. Try again."));
        }
      },
    });
  }

  private navigateAfterLogin(): void {
    const returnUrl = this.route.snapshot.queryParams['returnUrl'];
    if (returnUrl && returnUrl.startsWith('/') && !returnUrl.startsWith('/platform/login')) {
      this.router.navigateByUrl(returnUrl);
    } else {
      this.router.navigate(['/admin/apps']);
    }
  }
}
