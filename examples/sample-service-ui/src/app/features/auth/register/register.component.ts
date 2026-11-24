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
  selector: 'app-register',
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
            <app-card-title>Register user account</app-card-title>
            <app-card-description>
              Creates a tenant user account via UAA for application <code class="font-mono text-primary font-semibold">{{ appSlug }}</code>.
            </app-card-description>
          </app-card-header>

          <app-card-content>
            @if (errorMessage()) {
              <div class="mb-4">
                <app-alert variant="destructive" [title]="'Registration Error'">
                  {{ errorMessage() }}
                </app-alert>
              </div>
            }

            @if (successMessage()) {
              <div class="mb-4">
                <app-alert variant="default" [title]="'Registration Successful'">
                  {{ successMessage() }}
                  <div class="mt-2">
                    <a routerLink="/login" class="font-semibold underline">Proceed to Sign In &rarr;</a>
                  </div>
                </app-alert>
              </div>
            }

            <form (ngSubmit)="onSubmit()" class="space-y-4">
              <div class="grid grid-cols-2 gap-3">
                <app-form-field>
                  <label hlmLabel for="firstName">First name</label>
                  <input
                    hlmInput
                    id="firstName"
                    name="firstName"
                    type="text"
                    placeholder="Jane"
                    [(ngModel)]="firstName"
                    class="w-full"
                  />
                </app-form-field>

                <app-form-field>
                  <label hlmLabel for="lastName">Last name</label>
                  <input
                    hlmInput
                    id="lastName"
                    name="lastName"
                    type="text"
                    placeholder="Doe"
                    [(ngModel)]="lastName"
                    class="w-full"
                  />
                </app-form-field>
              </div>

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

              <div class="p-3 rounded bg-muted text-xs space-y-1 font-mono text-muted-foreground border">
                <div>App Slug: <span class="text-foreground font-semibold">{{ appSlug }}</span></div>
                <div>Tenant Slug: <span class="text-foreground font-semibold">{{ tenantSlug }}</span></div>
                <div>Client ID: <span class="text-foreground font-semibold">{{ clientId }}</span></div>
              </div>

              <button
                hlmBtn
                type="submit"
                class="w-full mt-2"
                [disabled]="isLoading() || !email || !password"
              >
                @if (isLoading()) {
                  <app-spinner [size]="16" class="mr-2"></app-spinner>
                  Registering...
                } @else {
                  Create Account
                }
              </button>
            </form>
          </app-card-content>

          <app-card-footer class="flex flex-col gap-2 border-t pt-4 text-center text-sm text-muted-foreground">
            <div>
              Already have an account?
              <a routerLink="/login" class="text-primary hover:underline font-medium">Sign in</a>
            </div>
          </app-card-footer>
        </app-card>
      </div>
    </div>
  `,
})
export class RegisterComponent {
  private authService = inject(AuthService);
  private router = inject(Router);

  email = '';
  password = '';
  firstName = '';
  lastName = '';

  isLoading = signal(false);
  errorMessage = signal<string | null>(null);
  successMessage = signal<string | null>(null);

  appSlug = environment.appSlug;
  tenantSlug = environment.tenantSlug;
  clientId = environment.clientId;

  onSubmit(): void {
    if (!this.email || !this.password) return;

    this.isLoading.set(true);
    this.errorMessage.set(null);
    this.successMessage.set(null);

    this.authService
      .register({
        email: this.email,
        password: this.password,
        firstName: this.firstName,
        lastName: this.lastName,
      })
      .subscribe({
        next: () => {
          this.isLoading.set(false);
          this.successMessage.set('Account created successfully. You can now log in.');
        },
        error: (err) => {
          this.isLoading.set(false);
          const detail = err.error?.message || err.message || 'Registration failed. Check if user already exists.';
          this.errorMessage.set(detail);
        },
      });
  }
}
