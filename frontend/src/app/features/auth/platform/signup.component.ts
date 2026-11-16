import { Component, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { AuthService } from '../../../core/auth/auth.service';

@Component({
  selector: 'app-platform-signup',
  standalone: true,
  imports: [CommonModule, ReactiveFormsModule, RouterLink],
  template: `
    <div class="w-full max-w-md mx-auto p-6 bg-card border rounded-lg shadow-sm">
      <div class="mb-6 text-center">
        <h1 class="text-2xl font-bold tracking-tight text-foreground">Create Platform Account</h1>
        <p class="text-sm text-muted-foreground mt-1">Start managing your applications and identities</p>
      </div>

      <div *ngIf="submitted()" class="p-4 rounded-md bg-green-500/10 border border-green-500/20 text-green-700 dark:text-green-300">
        <h2 class="font-semibold text-sm">Check your email</h2>
        <p class="text-xs mt-1">
          A verification link has been sent to <strong>{{ submittedEmail() }}</strong>. Please check your inbox to activate your account.
        </p>
        <div class="mt-4">
          <a routerLink="/platform/login" class="text-xs font-semibold text-primary underline underline-offset-4">
            Proceed to Login
          </a>
        </div>
      </div>

      <form *ngIf="!submitted()" [formGroup]="signupForm" (ngSubmit)="onSubmit()" class="space-y-4">
        <div *ngIf="errorMessage()" class="p-3 rounded-md bg-destructive/10 border border-destructive/20 text-xs text-destructive">
          {{ errorMessage() }}
        </div>

        <div class="grid grid-cols-2 gap-4">
          <div>
            <label class="block text-xs font-medium text-foreground mb-1" for="firstName">First Name</label>
            <input
              id="firstName"
              type="text"
              formControlName="firstName"
              placeholder="Jane"
              class="w-full px-3 py-2 border rounded-md text-sm bg-background focus:outline-none focus:ring-2 focus:ring-primary"
            />
          </div>
          <div>
            <label class="block text-xs font-medium text-foreground mb-1" for="lastName">Last Name</label>
            <input
              id="lastName"
              type="text"
              formControlName="lastName"
              placeholder="Doe"
              class="w-full px-3 py-2 border rounded-md text-sm bg-background focus:outline-none focus:ring-2 focus:ring-primary"
            />
          </div>
        </div>

        <div>
          <label class="block text-xs font-medium text-foreground mb-1" for="email">Email Address</label>
          <input
            id="email"
            type="email"
            formControlName="email"
            placeholder="jane.doe@example.com"
            class="w-full px-3 py-2 border rounded-md text-sm bg-background focus:outline-none focus:ring-2 focus:ring-primary"
          />
        </div>

        <div>
          <label class="block text-xs font-medium text-foreground mb-1" for="password">Password</label>
          <input
            id="password"
            type="password"
            formControlName="password"
            placeholder="••••••••••••"
            class="w-full px-3 py-2 border rounded-md text-sm bg-background focus:outline-none focus:ring-2 focus:ring-primary"
          />
          <p class="text-[11px] text-muted-foreground mt-1">Minimum 12 characters with upper, lower, and numeric or special characters.</p>
        </div>

        <div class="pt-2 border-t">
          <label class="block text-xs font-medium text-foreground mb-1" for="appName">Application Name</label>
          <input
            id="appName"
            type="text"
            formControlName="appName"
            (input)="onAppNameChange()"
            placeholder="Acme Portal"
            class="w-full px-3 py-2 border rounded-md text-sm bg-background focus:outline-none focus:ring-2 focus:ring-primary"
          />
        </div>

        <div>
          <label class="block text-xs font-medium text-foreground mb-1" for="appSlug">Application Slug</label>
          <input
            id="appSlug"
            type="text"
            formControlName="appSlug"
            (input)="isSlugManuallyEdited = true"
            placeholder="acme-portal"
            class="w-full px-3 py-2 border rounded-md text-sm bg-background focus:outline-none focus:ring-2 focus:ring-primary"
          />
          <p class="text-[11px] text-muted-foreground mt-1">Unique URL identifier (lowercase letters, numbers, hyphens).</p>
        </div>

        <button
          type="submit"
          [disabled]="signupForm.invalid || loading()"
          class="w-full py-2.5 px-4 bg-primary text-primary-foreground font-medium text-sm rounded-md hover:bg-primary/90 disabled:opacity-50 transition-colors"
        >
          <span *ngIf="loading()">Creating account...</span>
          <span *ngIf="!loading()">Create Account</span>
        </button>
      </form>

      <div *ngIf="!submitted()" class="mt-6 text-center text-xs text-muted-foreground">
        Already have a platform account?
        <a routerLink="/platform/login" class="font-semibold text-primary underline underline-offset-4 ml-1">
          Sign In
        </a>
      </div>
    </div>
  `
})
export class PlatformSignupComponent {
  private fb = inject(FormBuilder);
  private authService = inject(AuthService);

  loading = signal(false);
  submitted = signal(false);
  submittedEmail = signal('');
  errorMessage = signal<string | null>(null);
  isSlugManuallyEdited = false;

  signupForm = this.fb.group({
    firstName: ['', [Validators.required, Validators.maxLength(100)]],
    lastName: ['', [Validators.required, Validators.maxLength(100)]],
    email: ['', [Validators.required, Validators.email]],
    password: ['', [Validators.required, Validators.minLength(12)]],
    appName: ['', [Validators.required, Validators.minLength(2), Validators.maxLength(100)]],
    appSlug: ['', [Validators.required, Validators.pattern(/^[a-z0-9][a-z0-9-]{1,61}[a-z0-9]$/)]]
  });

  onAppNameChange(): void {
    if (!this.isSlugManuallyEdited) {
      const name = this.signupForm.get('appName')?.value || '';
      const slug = name
        .toLowerCase()
        .trim()
        .replace(/[^a-z0-9\s-]/g, '')
        .replace(/[\s_]+/g, '-')
        .replace(/^-+|-+$/g, '');
      this.signupForm.get('appSlug')?.setValue(slug, { emitEvent: false });
    }
  }

  onSubmit(): void {
    if (this.signupForm.invalid) {
      return;
    }

    this.loading.set(true);
    this.errorMessage.set(null);

    const val = this.signupForm.value;
    const request = {
      firstName: val.firstName!,
      lastName: val.lastName!,
      email: val.email!,
      password: val.password!,
      appName: val.appName!,
      appSlug: val.appSlug!
    };

    this.authService.signupPlatform(request).subscribe({
      next: () => {
        this.loading.set(false);
        this.submittedEmail.set(request.email);
        this.submitted.set(true);
      },
      error: (err) => {
        this.loading.set(false);
        this.errorMessage.set(err?.error?.detail || err?.message || 'Signup failed. Please try again.');
      }
    });
  }
}
