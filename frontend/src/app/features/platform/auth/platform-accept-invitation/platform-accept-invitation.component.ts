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
  selector: 'app-platform-accept-invitation',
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
  templateUrl: './platform-accept-invitation.component.html',
})
export class PlatformAcceptInvitationComponent implements OnInit {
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
      firstName: ['', [Validators.required, Validators.maxLength(100)]],
      lastName: ['', [Validators.required, Validators.maxLength(100)]],
      password: ['', passwordValidators],
      confirmPassword: ['', [Validators.required]],
    },
    {
      validators: (group) => {
        const p = group.get('password')?.value;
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

    const val = this.form.value;
    const request = {
      token: this.token,
      password: val.password!,
      firstName: val.firstName!,
      lastName: val.lastName!,
    };

    this.authService.acceptInvitation(request).subscribe({
      next: () => {
        this.loading.set(false);
        this.success.set(true);
      },
      error: (err) => {
        this.loading.set(false);
        this.errorMessage.set(problemMessage(err, 'Invitation is invalid or has expired.'));
      },
    });
  }
}
