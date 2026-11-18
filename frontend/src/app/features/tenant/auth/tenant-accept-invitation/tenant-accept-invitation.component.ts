import { Component, OnInit, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { TenantAuthService } from '../../../../services/tenant';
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
  selector: 'app-tenant-accept-invitation',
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
        return p === c ? null : { mismatch: true };
      },
    },
  );

  ngOnInit(): void {
    const slug =
      this.route.snapshot.paramMap.get('appSlug') ||
      this.route.parent?.snapshot.paramMap.get('appSlug') ||
      '';
    this.appSlug.set(slug);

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

    const { firstName, lastName, password } = this.form.value;

    this.tenantAuthService
      .acceptInvitation(this.appSlug(), {
        token: this.token,
        firstName: firstName!,
        lastName: lastName!,
        password: password!,
      })
      .subscribe({
        next: () => {
          this.loading.set(false);
          this.success.set(true);
        },
        error: (err) => {
          this.loading.set(false);
          this.errorMessage.set(
            problemMessage(err, 'Failed to accept invitation. The link may have expired.'),
          );
        },
      });
  }
}
