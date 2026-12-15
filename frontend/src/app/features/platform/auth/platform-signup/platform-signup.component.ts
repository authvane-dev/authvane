import { Component, inject, signal, viewChild } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { PlatformAuthService } from '../../../../services/platform';
import { problemCode, problemMessage } from '../../../../core/errors/problem-message';
import { PASSWORD_HINT, passwordValidators } from '../../../../shared/validators/password';
import { environment, getTurnstileSiteKey } from '../../../../../environments/environment';
import { TurnstileComponent } from '../../../../shared/turnstile/turnstile.component';
import {
  AlertComponent,
  ButtonDirective,
  InputDirective,
  LabelDirective,
  FormFieldComponent,
  FormHintComponent,
  PasswordToggleComponent,
  SpinnerComponent,
} from '../../../../shared/ui';

@Component({
  selector: 'app-platform-signup',
  standalone: true,
  imports: [
    ReactiveFormsModule,
    RouterLink,
    AlertComponent,
    ButtonDirective,
    InputDirective,
    LabelDirective,
    FormFieldComponent,
    FormHintComponent,
    PasswordToggleComponent,
    SpinnerComponent,
    TurnstileComponent,
  ],
  templateUrl: './platform-signup.component.html',
})
export class PlatformSignupComponent {
  private fb = inject(FormBuilder);
  private authService = inject(PlatformAuthService);

  protected readonly passwordHint = PASSWORD_HINT;

  loading = signal(false);
  submitted = signal(false);
  submittedEmail = signal('');
  signupDisabledByServer = signal(false);
  errorMessage = signal<string | null>(null);
  turnstileToken = signal<string | null>(null);
  turnstileError = signal<string | null>(null);
  readonly turnstileEnabled = () => getTurnstileSiteKey().length > 0;
  protected get signupDisabled(): boolean {
    return !environment.platformSignupEnabled || this.signupDisabledByServer();
  }
  protected get emailDeliveryEnabled(): boolean {
    return environment.emailDeliveryEnabled;
  }
  private readonly turnstile = viewChild(TurnstileComponent);
  isSlugManuallyEdited = false;

  signupForm = this.fb.group({
    firstName: ['', [Validators.required, Validators.maxLength(100)]],
    lastName: ['', [Validators.required, Validators.maxLength(100)]],
    email: ['', [Validators.required, Validators.email]],
    password: ['', passwordValidators],
    appName: ['', [Validators.required, Validators.minLength(2), Validators.maxLength(100)]],
    appSlug: ['', [Validators.required, Validators.pattern(/^[a-z0-9][a-z0-9-]{1,61}[a-z0-9]$/)]],
  });

  onAppNameChange(): void {
    if (!this.isSlugManuallyEdited) {
      const name = this.signupForm.get('appName')?.value || '';
      const slug = name
        .toLowerCase()
        .trim()
        .replace(/[^a-z0-9\s-]/g, '')
        .replace(/[\s_]+/g, '-')
        .replace(/^-+|-+$/g, '');
      this.signupForm.get('appSlug')?.setValue(slug, { emitEvent: false });
    }
  }

  onSubmit(): void {
    if (this.signupForm.invalid || (this.turnstileEnabled() && !this.turnstileToken())) {
      return;
    }

    this.loading.set(true);
    this.errorMessage.set(null);

    const val = this.signupForm.value;
    const turnstileToken = this.turnstileToken() || undefined;
    const request = {
      firstName: val.firstName!,
      lastName: val.lastName!,
      email: val.email!,
      password: val.password!,
      appName: val.appName!,
      appSlug: val.appSlug!,
      ...(turnstileToken ? { turnstileToken } : {}),
    };

    this.authService.signup(request).subscribe({
      next: () => {
        this.loading.set(false);
        this.submittedEmail.set(request.email);
        this.submitted.set(true);
      },
      error: (err) => {
        this.loading.set(false);
        this.turnstile()?.reset();
        if (problemCode(err) === 'platform_signup_disabled') {
          this.signupDisabledByServer.set(true);
          return;
        }
        this.errorMessage.set(problemMessage(err, 'Signup failed. Please try again.'));
      },
    });
  }
}
