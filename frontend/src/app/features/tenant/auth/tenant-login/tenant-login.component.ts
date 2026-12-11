import { Component, OnInit, inject, input, signal, viewChild } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { TenantAuthService } from '../../../../services/tenant';
import { SessionStore } from '../../../../core/auth/session-store';
import { consoleClientId } from '../../../../core/auth/console-client';
import { problemCode, problemMessage } from '../../../../core/errors/problem-message';
import { getTurnstileSiteKey } from '../../../../../environments/environment';
import { TurnstileComponent } from '../../../../shared/turnstile/turnstile.component';
import { TokenResponse } from '../../../../core/api/model/models';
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
  selector: 'app-tenant-login',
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
  templateUrl: './tenant-login.component.html',
})
export class TenantLoginComponent implements OnInit {
  private fb = inject(FormBuilder);
  private route = inject(ActivatedRoute);
  private router = inject(Router);
  private tenantAuthService = inject(TenantAuthService);
  private sessionStore = inject(SessionStore);

  readonly appSlug = input.required<string>();
  loading = signal(false);
  errorMessage = signal<string | null>(null);
  turnstileToken = signal<string | null>(null);
  turnstileError = signal<string | null>(null);
  readonly turnstileEnabled = () => getTurnstileSiteKey().length > 0;
  private readonly turnstile = viewChild(TurnstileComponent);

  mfaToken = signal<string | null>(null);
  mfaDigits = signal<number>(6);
  mfaLoading = signal(false);
  mfaError = signal<string | null>(null);

  form = this.fb.group({
    email: ['', [Validators.required, Validators.email]],
    password: ['', [Validators.required]],
  });

  ngOnInit(): void {
    const errorParam = this.route.snapshot.queryParamMap.get('error');
    if (errorParam === 'forbidden') {
      this.errorMessage.set('Access forbidden: Tenant Manager privileges required.');
    }
    if (this.route.snapshot.queryParamMap.get('mfaExpired') === '1') {
      this.errorMessage.set('Your sign-in expired. Sign in again.');
    }
  }

  onSubmit(): void {
    if (
      this.form.invalid ||
      this.loading() ||
      (this.turnstileEnabled() && !this.turnstileToken())
    ) {
      return;
    }

    const slug = this.appSlug();
    const email = this.form.value.email!.trim().toLowerCase();
    const password = this.form.value.password!;
    const clientId = consoleClientId(slug);
    const turnstileToken = this.turnstileToken() || undefined;

    this.loading.set(true);
    this.errorMessage.set(null);

    this.tenantAuthService
      .login(slug, { email, password, clientId, ...(turnstileToken ? { turnstileToken } : {}) })
      .subscribe({
        next: (tokens) => this.completeLogin(tokens),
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
            const returnUrl = this.route.snapshot.queryParamMap.get('returnUrl');
            this.router.navigate(['/', slug, 'mfa-setup'], {
              state: {
                mfaToken: body.mfaToken,
                digits: typeof body.digits === 'number' ? body.digits : 6,
                returnUrl,
              },
            });
          } else {
            this.errorMessage.set(problemMessage(err, 'Invalid email or password.'));
          }
        },
      });
  }

  onMfaSubmit(submission: MfaCodeSubmission): void {
    const token = this.mfaToken();
    if (!token) return;
    const slug = this.appSlug();

    this.mfaLoading.set(true);
    this.mfaError.set(null);

    const req$ =
      submission.mode === 'totp'
        ? this.tenantAuthService.verifyMfaOtp(slug, token, submission.value)
        : this.tenantAuthService.verifyMfaRecoveryCode(slug, token, submission.value);

    req$.subscribe({
      next: (tokens) => this.completeLogin(tokens),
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

  private completeLogin(tokens: TokenResponse): void {
    const slug = this.appSlug();
    if (!tokens.accessToken) {
      this.loading.set(false);
      this.mfaLoading.set(false);
      this.errorMessage.set('Authentication failed: no access token returned.');
      return;
    }

    this.sessionStore.setAppSession(slug, tokens.accessToken, tokens.refreshToken);
    this.sessionStore.setActiveScope({ kind: 'app', appSlug: slug });

    this.tenantAuthService.getMe().subscribe({
      next: (me) => {
        this.loading.set(false);
        this.mfaLoading.set(false);
        if (me.principalType === 'USER' && me.isTenantManager && me.appSlug === slug) {
          const returnUrl = this.route.snapshot.queryParamMap.get('returnUrl');
          if (returnUrl) {
            this.router.navigateByUrl(returnUrl);
          } else {
            this.router.navigate([slug, 'tenant', 'overview']);
          }
        } else {
          this.sessionStore.clearAppSession(slug);
          this.mfaToken.set(null);
          this.errorMessage.set('You do not have permission to access this management console.');
        }
      },
      error: () => {
        this.loading.set(false);
        this.mfaLoading.set(false);
        this.sessionStore.clearAppSession(slug);
        this.mfaToken.set(null);
        this.errorMessage.set('Failed to verify tenant manager permissions.');
      },
    });
  }
}
