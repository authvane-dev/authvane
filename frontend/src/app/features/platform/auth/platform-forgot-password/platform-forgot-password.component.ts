import { Component, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { PlatformAuthService } from '../../../../services/platform';

@Component({
  selector: 'app-platform-forgot-password',
  standalone: true,
  imports: [CommonModule, ReactiveFormsModule, RouterLink],
  templateUrl: './platform-forgot-password.component.html',
  styleUrl: './platform-forgot-password.component.css',
})
export class PlatformForgotPasswordComponent {
  private fb = inject(FormBuilder);
  private authService = inject(PlatformAuthService);

  loading = signal(false);
  submitted = signal(false);
  submittedEmail = signal('');

  form = this.fb.group({
    email: ['', [Validators.required, Validators.email]],
  });

  onSubmit(): void {
    if (this.form.invalid) {
      return;
    }

    this.loading.set(true);
    const email = this.form.value.email!;

    this.authService.forgotPassword(email).subscribe({
      next: () => {
        this.loading.set(false);
        this.submittedEmail.set(email);
        this.submitted.set(true);
      },
      error: () => {
        // Even on error, show generic success message to prevent user enumeration
        this.loading.set(false);
        this.submittedEmail.set(email);
        this.submitted.set(true);
      },
    });
  }
}
