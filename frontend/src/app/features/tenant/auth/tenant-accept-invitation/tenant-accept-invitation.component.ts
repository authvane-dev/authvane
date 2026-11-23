import { Component, OnInit, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { TenantAuthService } from '../../../../services/tenant';
import { problemMessage } from '../../../../core/errors/problem-message';
import { PASSWORD_HINT, passwordValidators } from '../../../../shared/validators/password';
import {
  AlertComponent,
  ButtonDirective,
  InputDirective,
  LabelDirective,
  FormFieldComponent,
  FormErrorComponent,
  FormHintComponent,
  PasswordToggleComponent,
  SpinnerComponent,
} from '../../../../shared/ui';

@Component({
  selector: 'app-tenant-accept-invitation',
  standalone: true,
  imports: [
    ReactiveFormsModule,
    RouterLink,
    AlertComponent,
    ButtonDirective,
    InputDirective,
    LabelDirective,
    FormFieldComponent,
    FormErrorComponent,
    FormHintComponent,
    PasswordToggleComponent,
    SpinnerComponent,
  ],
  templateUrl: './tenant-accept-invitation.component.html',
})
export class TenantAcceptInvitationComponent implements OnInit {
  private fb = inject(FormBuilder);
  private route = inject(ActivatedRoute);
  private tenantAuthService = inject(TenantAuthService);

  protected readonly passwordHint = PASSWORD_HINT;

  appSlug = signal<string>('Application');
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
        return p && c && p !== c ? { passwordMismatch: true } : null;
      },
    },
  );

  ngOnInit(): void {
    let currentRoute: ActivatedRoute | null = this.route;
    let slug = currentRoute.snapshot.paramMap.get('appSlug');
    while (!slug && currentRoute.parent) {
      currentRoute = currentRoute.parent;
      slug = currentRoute.snapshot.paramMap.get('appSlug');
    }
    if (slug) {
      this.appSlug.set(slug);
    }

    this.token = this.extractTokenFromFragment();
    if (!this.token) {
      this.noTokenError.set(true);
      return;
    }

    if (typeof window !== 'undefined' && window.history) {
      window.history.replaceState(null, '', window.location.pathname + window.location.search);
    }
  }

  onSubmit(): void {
    if (this.form.invalid || !this.token || this.loading()) {
      return;
    }

    this.loading.set(true);
    this.errorMessage.set(null);

    const val = this.form.value;
    const request = {
      token: this.token,
      firstName: val.firstName!,
      lastName: val.lastName!,
      password: val.password!,
    };

    this.tenantAuthService.acceptInvitation(this.appSlug(), request).subscribe({
      next: () => {
        this.loading.set(false);
        this.success.set(true);
      },
      error: (err) => {
        this.loading.set(false);
        this.errorMessage.set(
          problemMessage(err, 'Failed to accept invitation. Link may be expired or already used.'),
        );
      },
    });
  }

  private extractTokenFromFragment(): string | null {
    if (typeof window === 'undefined') {
      return null;
    }
    const hash = window.location.hash;
    if (!hash || !hash.startsWith('#token=')) {
      return null;
    }
    return hash.substring('#token='.length);
  }
}
