import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { AppAuthService } from '../../../../core/api/api/app-auth.service';
import { MeService } from '../../../../core/api/api/me.service';
import { SessionStore } from '../../../../core/auth/session-store';

@Component({
  selector: 'app-tenant-login',
  standalone: true,
  imports: [CommonModule, ReactiveFormsModule, RouterLink],
  template: `
    <div class="w-full max-w-md mx-auto p-6 bg-card border rounded-lg shadow-sm">
      <div class="mb-6 text-center">
        <h1 class="text-2xl font-bold tracking-tight text-foreground">{{ appSlug() }}</h1>
        <p class="text-sm text-muted-foreground mt-1">Tenant Management Console</p>
      </div>

      <!-- Error / Forbidden message -->
      <div *ngIf="errorMessage()" class="mb-4 p-3 rounded-md bg-destructive/10 border border-destructive/20 text-xs text-destructive">
        {{ errorMessage() }}
      </div>

      <form [formGroup]="form" (ngSubmit)="onSubmit()" class="space-y-4">
        <div>
          <label class="block text-xs font-medium text-foreground mb-1" for="email">Work Email</label>
          <input
            id="email"
            type="email"
            formControlName="email"
            placeholder="admin@tenant.com"
            class="w-full px-3 py-2 border rounded-md text-sm bg-background focus:outline-none focus:ring-2 focus:ring-primary"
          />
        </div>

        <div>
          <div class="flex items-center justify-between mb-1">
            <label class="block text-xs font-medium text-foreground" for="password">Password</label>
            <a
              [routerLink]="['/' + appSlug(), 'reset-password']"
              class="text-xs text-primary hover:underline"
            >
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
          [disabled]="form.invalid || loading()"
          class="w-full py-2.5 px-4 bg-primary text-primary-foreground font-medium text-sm rounded-md hover:bg-primary/90 disabled:opacity-50 transition-colors shadow-sm"
        >
          <span *ngIf="loading()">Signing in...</span>
          <span *ngIf="!loading()">Sign In to Console</span>
        </button>
      </form>
    </div>
  `
})
export class TenantLoginComponent implements OnInit {
  private fb = inject(FormBuilder);
  private route = inject(ActivatedRoute);
  private router = inject(Router);
  private appAuthService = inject(AppAuthService);
  private meService = inject(MeService);
  private sessionStore = inject(SessionStore);

  appSlug = signal<string>('Application');
  loading = signal(false);
  errorMessage = signal<string | null>(null);

  form = this.fb.group({
    email: ['', [Validators.required, Validators.email]],
    password: ['', [Validators.required]]
  });

  ngOnInit(): void {
    const slug = this.route.snapshot.paramMap.get('appSlug');
    if (slug) {
      this.appSlug.set(slug);
    }

    const errorParam = this.route.snapshot.queryParamMap.get('error');
    if (errorParam === 'forbidden') {
      this.errorMessage.set('Access forbidden: Tenant Manager privileges required.');
    }
  }

  onSubmit(): void {
    if (this.form.invalid || this.loading()) {
      return;
    }

    const slug = this.appSlug();
    const email = this.form.value.email!.trim().toLowerCase();
    const password = this.form.value.password!;
    const clientId = 'console_' + slug;

    this.loading.set(true);
    this.errorMessage.set(null);

    this.appAuthService.appLogin(slug, { email, password, clientId }).subscribe({
      next: (tokens) => {
        if (!tokens.accessToken) {
          this.loading.set(false);
          this.errorMessage.set('Authentication failed: no access token returned.');
          return;
        }

        // Store session temporarily to execute me() request
        this.sessionStore.setAppSession(slug, tokens.accessToken, tokens.refreshToken);

        this.meService.me().subscribe({
          next: (me) => {
            this.loading.set(false);
            if (me.principalType === 'USER' && me.isTenantManager && me.appSlug === slug) {
              const returnUrl = this.route.snapshot.queryParamMap.get('returnUrl');
              if (returnUrl) {
                this.router.navigateByUrl(returnUrl);
              } else {
                this.router.navigate([slug, 'tenant', 'overview']);
              }
            } else {
              this.sessionStore.clearAppSession(slug);
              this.errorMessage.set('You do not have permission to access this management console.');
            }
          },
          error: () => {
            this.loading.set(false);
            this.sessionStore.clearAppSession(slug);
            this.errorMessage.set('Failed to verify tenant manager permissions.');
          }
        });
      },
      error: (err) => {
        this.loading.set(false);
        const detail = err?.error?.detail || err?.error?.message || 'Invalid credentials or login failed.';
        this.errorMessage.set(detail);
      }
    });
  }
}
