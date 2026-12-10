import { Component, inject, signal, viewChild } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink, ActivatedRoute } from '@angular/router';
import { PlatformAuthService } from '../../../../services/platform';
import { problemCode, problemMessage } from '../../../../core/errors/problem-message';
import { getTurnstileSiteKey } from '../../../../../environments/environment';
import { TurnstileComponent } from '../../../../shared/turnstile/turnstile.component';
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
  private readonly turnstile = viewChild(TurnstileComponent);

  loginForm = this.fb.group({
    email: ['', [Validators.required, Validators.email]],
    password: ['', [Validators.required]],
  });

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
          const returnUrl = this.route.snapshot.queryParams['returnUrl'];
          if (returnUrl && returnUrl.startsWith('/') && !returnUrl.startsWith('/platform/login')) {
            this.router.navigateByUrl(returnUrl);
          } else {
            this.router.navigate(['/admin/apps']);
          }
        },
        error: (err) => {
          this.loading.set(false);
          this.turnstile()?.reset();
          if (problemCode(err) === 'account_not_verified') {
            this.notVerifiedWarning.set(true);
          } else {
            this.errorMessage.set(problemMessage(err, 'Invalid email or password.'));
          }
        },
      });
  }
}
