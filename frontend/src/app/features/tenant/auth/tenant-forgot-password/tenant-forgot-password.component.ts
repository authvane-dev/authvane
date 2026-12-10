import { HttpErrorResponse } from '@angular/common/http';
import { Component, inject, input, signal, viewChild } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { TenantAuthService } from '../../../../services/tenant';
import { consoleClientId } from '../../../../core/auth/console-client';
import { problemMessage } from '../../../../core/errors/problem-message';
import { getTurnstileSiteKey } from '../../../../../environments/environment';
import { TurnstileComponent } from '../../../../shared/turnstile/turnstile.component';
import {
  AlertComponent,
  ButtonDirective,
  InputDirective,
  LabelDirective,
  FormFieldComponent,
  SpinnerComponent,
} from '../../../../shared/ui';

@Component({
  selector: 'app-tenant-forgot-password',
  standalone: true,
  imports: [
    ReactiveFormsModule,
    RouterLink,
    AlertComponent,
    ButtonDirective,
    InputDirective,
    LabelDirective,
    FormFieldComponent,
    SpinnerComponent,
    TurnstileComponent,
  ],
  templateUrl: './tenant-forgot-password.component.html',
})
export class TenantForgotPasswordComponent {
  readonly appSlug = input.required<string>();

  private fb = inject(FormBuilder);
  private authService = inject(TenantAuthService);

  loading = signal(false);
  submitted = signal(false);
  submittedEmail = signal('');
  errorMessage = signal<string | null>(null);
  turnstileToken = signal<string | null>(null);
  turnstileError = signal<string | null>(null);
  readonly turnstileEnabled = () => getTurnstileSiteKey().length > 0;
  private readonly turnstile = viewChild(TurnstileComponent);

  form = this.fb.group({
    email: ['', [Validators.required, Validators.email]],
  });

  onSubmit(): void {
    if (
      this.form.invalid ||
      this.loading() ||
      (this.turnstileEnabled() && !this.turnstileToken())
    ) {
      return;
    }

    this.loading.set(true);
    this.errorMessage.set(null);
    const email = this.form.value.email!.trim().toLowerCase();
    const slug = this.appSlug();
    const clientId = consoleClientId(slug);
    const turnstileToken = this.turnstileToken() || undefined;

    this.authService
      .forgotPassword(slug, { email, clientId, ...(turnstileToken ? { turnstileToken } : {}) })
      .subscribe({
        next: () => {
          this.loading.set(false);
          this.submittedEmail.set(email);
          this.submitted.set(true);
        },
        error: (err: HttpErrorResponse) => {
          this.loading.set(false);
          this.turnstile()?.reset();
          // If 404 or enumeration-safe backend response, treat as generic success
          if (err.status === 404) {
            this.submittedEmail.set(email);
            this.submitted.set(true);
          } else {
            this.errorMessage.set(problemMessage(err, 'Failed to process password reset request.'));
          }
        },
      });
  }
}
