import { Component, OnInit, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { PlatformAuthService } from '../../../../services/platform';
import { problemMessage } from '../../../../core/errors/problem-message';
import { PASSWORD_HINT, passwordValidators } from '../../../../shared/validators/password';
import {
  ButtonDirective,
  InputDirective,
  LabelDirective,
  CardComponent,
  FormFieldComponent,
  FormErrorComponent,
} from '../../../../shared/ui';

@Component({
  selector: 'app-platform-reset-password',
  standalone: true,
  imports: [
    ReactiveFormsModule,
    RouterLink,
    ButtonDirective,
    InputDirective,
    LabelDirective,
    CardComponent,
    FormFieldComponent,
    FormErrorComponent,
  ],
  templateUrl: './platform-reset-password.component.html',
})
export class PlatformResetPasswordComponent implements OnInit {
  private fb = inject(FormBuilder);
  private authService = inject(PlatformAuthService);

  protected readonly passwordHint = PASSWORD_HINT;

  loading = signal(false);
  success = signal(false);
  errorMessage = signal<string | null>(null);
  noTokenError = signal(false);
  token: string | null = null;

  form = this.fb.group(
    {
      newPassword: ['', passwordValidators],
      confirmPassword: ['', [Validators.required]],
    },
    {
      validators: (group) => {
        const p = group.get('newPassword')?.value;
        const c = group.get('confirmPassword')?.value;
        return p === c ? null : { mismatch: true };
      },
    },
  );

  ngOnInit(): void {
    this.token = this.extractTokenFromFragment();
    if (!this.token) {
      this.noTokenError.set(true);
      return;
    }

    // Strip token from browser URL history
    if (typeof window !== 'undefined' && window.history) {
      window.history.replaceState(null, '', window.location.pathname + window.location.search);
    }
  }

  private extractTokenFromFragment(): string | null {
    if (typeof window === 'undefined') {
      return null;
    }
    const hash = window.location.hash;
    if (!hash) {
      return null;
    }
    const match = hash.match(/[#&]token=([^&]+)/);
    return match ? decodeURIComponent(match[1]) : null;
  }

  onSubmit(): void {
    if (this.form.invalid || !this.token) {
      return;
    }

    this.loading.set(true);
    this.errorMessage.set(null);

    const newPassword = this.form.value.newPassword!;

    this.authService.resetPassword(this.token, newPassword).subscribe({
      next: () => {
        this.loading.set(false);
        this.success.set(true);
      },
      error: (err) => {
        this.loading.set(false);
        this.errorMessage.set(
          problemMessage(err, 'Password reset failed. The link may have expired.'),
        );
      },
    });
  }
}
