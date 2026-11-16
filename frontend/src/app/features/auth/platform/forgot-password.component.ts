import { Component, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { AuthService } from '../../../core/auth/auth.service';

@Component({
  selector: 'app-platform-forgot-password',
  standalone: true,
  imports: [CommonModule, ReactiveFormsModule, RouterLink],
  template: `
    <div class="w-full max-w-md mx-auto p-6 bg-card border rounded-lg shadow-sm">
      <div class="mb-6 text-center">
        <h1 class="text-2xl font-bold tracking-tight text-foreground">Reset Password</h1>
        <p class="text-sm text-muted-foreground mt-1">Enter your email to receive recovery instructions</p>
      </div>

      <div *ngIf="submitted()" class="p-4 rounded-md bg-green-500/10 border border-green-500/20 text-green-700 dark:text-green-300">
        <h2 class="font-semibold text-sm">Check your inbox</h2>
        <p class="text-xs mt-1">
          If an account exists for <strong>{{ submittedEmail() }}</strong>, a password reset link has been sent.
        </p>
        <div class="mt-4">
          <a routerLink="/platform/login" class="text-xs font-semibold text-primary underline underline-offset-4">
            Return to Sign In
          </a>
        </div>
      </div>

      <form *ngIf="!submitted()" [formGroup]="form" (ngSubmit)="onSubmit()" class="space-y-4">
        <div>
          <label class="block text-xs font-medium text-foreground mb-1" for="email">Email Address</label>
          <input
            id="email"
            type="email"
            formControlName="email"
            placeholder="admin@example.com"
            class="w-full px-3 py-2 border rounded-md text-sm bg-background focus:outline-none focus:ring-2 focus:ring-primary"
          />
        </div>

        <button
          type="submit"
          [disabled]="form.invalid || loading()"
          class="w-full py-2.5 px-4 bg-primary text-primary-foreground font-medium text-sm rounded-md hover:bg-primary/90 disabled:opacity-50 transition-colors"
        >
          <span *ngIf="loading()">Sending reset link...</span>
          <span *ngIf="!loading()">Send Reset Link</span>
        </button>
      </form>

      <div *ngIf="!submitted()" class="mt-6 text-center text-xs text-muted-foreground">
        Remember your password?
        <a routerLink="/platform/login" class="font-semibold text-primary underline underline-offset-4 ml-1">
          Sign In
        </a>
      </div>
    </div>
  `
})
export class PlatformForgotPasswordComponent {
  private fb = inject(FormBuilder);
  private authService = inject(AuthService);

  loading = signal(false);
  submitted = signal(false);
  submittedEmail = signal('');

  form = this.fb.group({
    email: ['', [Validators.required, Validators.email]]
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
      }
    });
  }
}
