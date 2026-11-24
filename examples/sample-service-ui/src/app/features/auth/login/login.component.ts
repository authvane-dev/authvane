import { Component, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { AuthService } from '../../../core/auth/auth.service';
import {
  ButtonDirective,
  CardComponent,
  CardContentComponent,
  CardDescriptionComponent,
  CardFooterComponent,
  CardHeaderComponent,
  CardTitleComponent,
  FormFieldComponent,
  InputDirective,
  LabelDirective,
  AlertComponent,
  SpinnerComponent,
  PasswordToggleComponent,
} from '../../../shared/ui';
import { environment } from '../../../../environments/environment';

@Component({
  selector: 'app-login',
  standalone: true,
  imports: [
    CommonModule,
    FormsModule,
    RouterLink,
    ButtonDirective,
    CardComponent,
    CardContentComponent,
    CardDescriptionComponent,
    CardFooterComponent,
    CardHeaderComponent,
    CardTitleComponent,
    FormFieldComponent,
    InputDirective,
    LabelDirective,
    AlertComponent,
    SpinnerComponent,
    PasswordToggleComponent,
  ],
  template: `
    <div class="min-h-screen flex items-center justify-center bg-background px-4 py-12">
      <div class="w-full max-w-md">
        <app-card>
          <app-card-header>
            <div class="flex items-center gap-2 mb-2">
              <span class="inline-flex items-center justify-center w-8 h-8 rounded bg-primary text-primary-foreground font-mono font-bold text-sm">
                BH
              </span>
              <span class="text-xs font-mono uppercase tracking-wider text-muted-foreground">Sample Service UI</span>
            </div>
            <app-card-title>Sign in to your account</app-card-title>
            <app-card-description>
              Authenticating against UAA application <code class="font-mono text-primary font-semibold">{{ appSlug }}</code>
            </app-card-description>
          </app-card-header>

          <app-card-content>
            @if (errorMessage()) {
              <div class="mb-4">
                <app-alert variant="destructive" [title]="'Authentication Error'">
                  {{ errorMessage() }}
                </app-alert>
              </div>
            }

            <form (ngSubmit)="onSubmit()" class="space-y-4">
              <app-form-field>
                <label hlmLabel for="email">Email address</label>
                <input
                  hlmInput
                  id="email"
                  name="email"
                  type="email"
                  required
                  placeholder="name@example.com"
                  [(ngModel)]="email"
                  class="w-full"
                />
              </app-form-field>

              <app-form-field>
                <label hlmLabel for="password">Password</label>
                <div class="relative">
                  <input
                    #passwordInput
                    hlmInput
                    id="password"
                    name="password"
                    type="password"
                    required
                    placeholder="••••••••"
                    [(ngModel)]="password"
                    class="w-full pr-10"
                  />
                  <app-password-toggle [target]="passwordInput" />
                </div>
              </app-form-field>

              <button
                hlmBtn
                type="submit"
                class="w-full mt-2"
                [disabled]="isLoading() || !email || !password"
              >
                @if (isLoading()) {
                  <app-spinner [size]="16" class="mr-2"></app-spinner>
                  Signing in...
                } @else {
                  Sign In
                }
              </button>
            </form>
          </app-card-content>

          <app-card-footer class="flex flex-col gap-2 border-t pt-4 text-center text-sm text-muted-foreground">
            <div>
              Don't have an account?
              <a routerLink="/register" class="text-primary hover:underline font-medium">Create one now</a>
            </div>
            <div class="text-xs">
              Tenant: <code class="font-mono text-foreground">{{ tenantSlug }}</code>
            </div>
          </app-card-footer>
        </app-card>
      </div>
    </div>
  `,
})
export class LoginComponent {
  private authService = inject(AuthService);
  private router = inject(Router);

  email = '';
  password = '';
  isLoading = signal(false);
  errorMessage = signal<string | null>(null);

  appSlug = environment.appSlug;
  tenantSlug = environment.tenantSlug;

  onSubmit(): void {
    if (!this.email || !this.password) return;

    this.isLoading.set(true);
    this.errorMessage.set(null);

    this.authService.login({ email: this.email, password: this.password }).subscribe({
      next: () => {
        this.isLoading.set(false);
        this.router.navigate(['/']);
      },
      error: (err) => {
        this.isLoading.set(false);
        const detail = err.error?.message || err.message || 'Invalid email or password';
        this.errorMessage.set(detail);
      },
    });
  }
}
