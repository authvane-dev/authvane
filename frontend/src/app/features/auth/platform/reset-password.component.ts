import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { AuthService } from '../../../core/auth/auth.service';

@Component({
  selector: 'app-platform-reset-password',
  standalone: true,
  imports: [CommonModule, ReactiveFormsModule, RouterLink],
  template: `
    <div class="w-full max-w-md mx-auto p-6 bg-card border rounded-lg shadow-sm">
      <div class="mb-6 text-center">
        <h1 class="text-2xl font-bold tracking-tight text-foreground">Set New Password</h1>
        <p class="text-sm text-muted-foreground mt-1">Create a secure new password for your account</p>
      </div>

      <div *ngIf="noTokenError()" class="p-4 rounded-md bg-destructive/10 border border-destructive/20 text-destructive text-sm">
        <p>No valid password reset token provided. Please request a new password reset link.</p>
        <div class="mt-4 text-center">
          <a routerLink="/platform/forgot-password" class="text-xs font-semibold underline underline-offset-4">
            Request New Reset Link
          </a>
        </div>
      </div>

      <div *ngIf="success()" class="p-4 rounded-md bg-green-500/10 border border-green-500/20 text-green-700 dark:text-green-300">
        <h2 class="font-semibold text-sm">Password Updated!</h2>
        <p class="text-xs mt-1">Your password has been successfully reset. You can now log in with your new password.</p>
        <div class="mt-4">
          <a routerLink="/platform/login" class="inline-block px-4 py-2 bg-primary text-primary-foreground text-xs font-semibold rounded-md hover:bg-primary/90 transition-colors">
            Proceed to Sign In
          </a>
        </div>
      </div>

      <form *ngIf="!noTokenError() && !success()" [formGroup]="form" (ngSubmit)="onSubmit()" class="space-y-4">
        <div *ngIf="errorMessage()" class="p-3 rounded-md bg-destructive/10 border border-destructive/20 text-xs text-destructive">
          {{ errorMessage() }}
        </div>

        <div>
          <label class="block text-xs font-medium text-foreground mb-1" for="newPassword">New Password</label>
          <input
            id="newPassword"
            type="password"
            formControlName="newPassword"
            placeholder="••••••••••••"
            class="w-full px-3 py-2 border rounded-md text-sm bg-background focus:outline-none focus:ring-2 focus:ring-primary"
          />
          <p class="text-[11px] text-muted-foreground mt-1">At least 12 characters with upper, lower, and numbers or symbols.</p>
        </div>

        <div>
          <label class="block text-xs font-medium text-foreground mb-1" for="confirmPassword">Confirm Password</label>
          <input
            id="confirmPassword"
            type="password"
            formControlName="confirmPassword"
            placeholder="••••••••••••"
            class="w-full px-3 py-2 border rounded-md text-sm bg-background focus:outline-none focus:ring-2 focus:ring-primary"
          />
          <p *ngIf="form.hasError('mismatch') && form.get('confirmPassword')?.touched" class="text-[11px] text-destructive mt-1">
            Passwords do not match.
          </p>
        </div>

        <button
          type="submit"
          [disabled]="form.invalid || loading()"
          class="w-full py-2.5 px-4 bg-primary text-primary-foreground font-medium text-sm rounded-md hover:bg-primary/90 disabled:opacity-50 transition-colors"
        >
          <span *ngIf="loading()">Saving password...</span>
          <span *ngIf="!loading()">Reset Password</span>
        </button>
      </form>
    </div>
  `
})
export class PlatformResetPasswordComponent implements OnInit {
  private fb = inject(FormBuilder);
  private authService = inject(AuthService);

  loading = signal(false);
  success = signal(false);
  errorMessage = signal<string | null>(null);
  noTokenError = signal(false);
  token: string | null = null;

  form = this.fb.group({
    newPassword: ['', [Validators.required, Validators.minLength(12)]],
    confirmPassword: ['', [Validators.required]]
  }, {
    validators: (group) => {
      const p = group.get('newPassword')?.value;
      const c = group.get('confirmPassword')?.value;
      return p === c ? null : { mismatch: true };
    }
  });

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

    this.authService.resetPassword({ token: this.token, newPassword }).subscribe({
      next: () => {
        this.loading.set(false);
        this.success.set(true);
      },
      error: (err) => {
        this.loading.set(false);
        this.errorMessage.set(err?.error?.detail || err?.message || 'Password reset failed. The link may have expired.');
      }
    });
  }
}
