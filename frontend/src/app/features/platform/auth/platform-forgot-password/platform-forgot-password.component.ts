import { Component, inject, signal, viewChild } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { PlatformAuthService } from '../../../../services/platform';
import { problemCode, problemMessage } from '../../../../core/errors/problem-message';
import { environment, getTurnstileSiteKey } from '../../../../../environments/environment';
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
  selector: 'app-platform-forgot-password',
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
  templateUrl: './platform-forgot-password.component.html',
})
export class PlatformForgotPasswordComponent {
  private fb = inject(FormBuilder);
  private authService = inject(PlatformAuthService);

  loading = signal(false);
  submitted = signal(false);
  submittedEmail = signal('');
  errorMessage = signal<string | null>(null);
  turnstileToken = signal<string | null>(null);
  turnstileError = signal<string | null>(null);
  readonly turnstileEnabled = () => getTurnstileSiteKey().length > 0;
  protected get emailDeliveryEnabled(): boolean {
    return environment.emailDeliveryEnabled;
  }
  private readonly turnstile = viewChild(TurnstileComponent);

  form = this.fb.group({
    email: ['', [Validators.required, Validators.email]],
  });

  onSubmit(): void {
    if (this.form.invalid || (this.turnstileEnabled() && !this.turnstileToken())) {
      return;
    }

    this.loading.set(true);
    this.errorMessage.set(null);
    const email = this.form.value.email!;
    const turnstileToken = this.turnstileToken() || undefined;

    this.authService.forgotPassword(email, turnstileToken).subscribe({
      next: () => {
        this.loading.set(false);
        this.submittedEmail.set(email);
        this.submitted.set(true);
      },
      error: (err) => {
        this.loading.set(false);
        if (problemCode(err) === 'turnstile_failed') {
          this.turnstile()?.reset();
          this.errorMessage.set(problemMessage(err, 'Bot verification failed. Please try again.'));
          return;
        }
        // Headless privacy policy: always show success to prevent email enumeration
        this.submittedEmail.set(email);
        this.submitted.set(true);
      },
    });
  }
}
