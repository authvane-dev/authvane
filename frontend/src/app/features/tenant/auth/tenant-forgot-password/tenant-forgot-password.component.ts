import { HttpErrorResponse } from '@angular/common/http';
import { Component, inject, input, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { TenantAuthService } from '../../../../services/tenant';
import { consoleClientId } from '../../../../core/auth/console-client';
import { problemMessage } from '../../../../core/errors/problem-message';
import {
  ButtonDirective,
  InputDirective,
  LabelDirective,
  CardComponent,
  FormFieldComponent,
} from '../../../../shared/ui';

@Component({
  selector: 'app-tenant-forgot-password',
  standalone: true,
  imports: [
    ReactiveFormsModule,
    RouterLink,
    ButtonDirective,
    InputDirective,
    LabelDirective,
    CardComponent,
    FormFieldComponent,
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

  form = this.fb.group({
    email: ['', [Validators.required, Validators.email]],
  });

  onSubmit(): void {
    if (this.form.invalid || this.loading()) {
      return;
    }

    this.loading.set(true);
    this.errorMessage.set(null);

    const email = this.form.value.email!.trim();
    const slug = this.appSlug();
    const clientId = consoleClientId(slug);

    this.authService.forgotPassword(slug, { clientId, email }).subscribe({
      next: () => {
        this.loading.set(false);
        this.submittedEmail.set(email);
        this.submitted.set(true);
      },
      error: (err) => {
        this.loading.set(false);
        if (err instanceof HttpErrorResponse && err.status === 429) {
          this.errorMessage.set(problemMessage(err));
        } else {
          // Generic success message prevents user enumeration
          this.submittedEmail.set(email);
          this.submitted.set(true);
        }
      },
    });
  }
}
