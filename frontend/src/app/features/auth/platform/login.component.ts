import { Component, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink, ActivatedRoute } from '@angular/router';
import { AuthService } from '../../../core/auth/auth.service';

@Component({
  selector: 'app-platform-login',
  standalone: true,
  imports: [CommonModule, ReactiveFormsModule, RouterLink],
  template: `
    <div class="w-full max-w-md mx-auto p-6 bg-card border rounded-lg shadow-sm">
      <div class="mb-6 text-center">
        <h1 class="text-2xl font-bold tracking-tight text-foreground">Sign In</h1>
        <p class="text-sm text-muted-foreground mt-1">UAA Platform Management Console</p>
      </div>

      <div *ngIf="notVerifiedWarning()" class="p-4 mb-4 rounded-md bg-amber-500/10 border border-amber-500/20 text-amber-700 dark:text-amber-300 text-xs">
        <h2 class="font-semibold text-sm">Account Not Verified</h2>
        <p class="mt-1">
          Your account has not been verified yet. Please check your inbox for the activation link before signing in.
        </p>
      </div>

      <div *ngIf="errorMessage()" class="p-3 mb-4 rounded-md bg-destructive/10 border border-destructive/20 text-xs text-destructive">
        {{ errorMessage() }}
      </div>

      <form [formGroup]="loginForm" (ngSubmit)="onSubmit()" class="space-y-4">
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

        <div>
          <div class="flex justify-between items-center mb-1">
            <label class="text-xs font-medium text-foreground" for="password">Password</label>
            <a routerLink="/platform/forgot-password" class="text-xs text-primary hover:underline">
              Forgot password?
            </a>
          </div>
          <input
            id="password"
            type="password"
            formControlName="password"
            placeholder="••••••••••••"
            class="w-full px-3 py-2 border rounded-md text-sm bg-background focus:outline-none focus:ring-2 focus:ring-primary"
          />
        </div>

        <button
          type="submit"
          [disabled]="loginForm.invalid || loading()"
          class="w-full py-2.5 px-4 bg-primary text-primary-foreground font-medium text-sm rounded-md hover:bg-primary/90 disabled:opacity-50 transition-colors"
        >
          <span *ngIf="loading()">Signing in...</span>
          <span *ngIf="!loading()">Sign In</span>
        </button>
      </form>

      <div class="mt-6 text-center text-xs text-muted-foreground">
        Don't have a platform account?
        <a routerLink="/platform/signup" class="font-semibold text-primary underline underline-offset-4 ml-1">
          Register
        </a>
      </div>
    </div>
  `
})
export class PlatformLoginComponent {
  private fb = inject(FormBuilder);
  private authService = inject(AuthService);
  private router = inject(Router);
  private route = inject(ActivatedRoute);

  loading = signal(false);
  errorMessage = signal<string | null>(null);
  notVerifiedWarning = signal(false);

  loginForm = this.fb.group({
    email: ['', [Validators.required, Validators.email]],
    password: ['', [Validators.required]]
  });

  onSubmit(): void {
    if (this.loginForm.invalid) {
      return;
    }

    this.loading.set(true);
    this.errorMessage.set(null);
    this.notVerifiedWarning.set(false);

    const email = this.loginForm.value.email!;
    const password = this.loginForm.value.password!;

    this.authService.loginPlatform({ email, password }).subscribe({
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
        const errCode = err?.error?.code || err?.error?.error;
        if (errCode === 'account_not_verified') {
          this.notVerifiedWarning.set(true);
        } else {
          this.errorMessage.set(err?.error?.detail || err?.message || 'Invalid email or password.');
        }
      }
    });
  }
}
