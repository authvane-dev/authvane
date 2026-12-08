import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { ActivatedRoute } from '@angular/router';
import { AuthService } from '../../../core/auth/auth.service';
import { IdentityProviderSummary } from '../../../core/auth/auth.models';
import {
  AlertComponent,
  ButtonDirective,
  CardComponent,
  CardContentComponent,
  CardDescriptionComponent,
  CardFooterComponent,
  CardHeaderComponent,
  CardTitleComponent,
  SpinnerComponent,
} from '../../../shared/ui';
import { environment } from '../../../../environments/environment';

@Component({
  selector: 'app-login',
  standalone: true,
  imports: [
    CommonModule,
    ButtonDirective,
    CardComponent,
    CardContentComponent,
    CardDescriptionComponent,
    CardFooterComponent,
    CardHeaderComponent,
    CardTitleComponent,
    AlertComponent,
    SpinnerComponent,
  ],
  template: `
    <div class="min-h-screen flex items-center justify-center bg-background px-4 py-12">
      <div class="w-full max-w-md">
        <app-card>
          <app-card-header>
            <div class="flex items-center gap-2 mb-2">
              <span
                class="inline-flex items-center justify-center w-8 h-8 rounded bg-primary text-primary-foreground font-mono font-bold text-sm"
              >
                AV
              </span>
              <span class="text-xs font-mono uppercase tracking-wider text-muted-foreground">
                Google Login Demo
              </span>
            </div>
            <app-card-title>Sign in with Google</app-card-title>
            <app-card-description>
              Authenticating against Authvane application
              <code class="font-mono text-primary font-semibold">{{ appSlug }}</code>
            </app-card-description>
          </app-card-header>

          <app-card-content class="space-y-4">
            @if (errorMessage()) {
              <app-alert tone="error" title="Authentication Error">
                {{ errorMessage() }}
              </app-alert>
            }

            @if (loadingProviders()) {
              <div class="flex items-center justify-center gap-2 py-6 text-sm text-muted-foreground">
                <app-spinner [size]="16" />
                <span>Checking enabled Google provider…</span>
              </div>
            } @else if (googleProvider(); as provider) {
              <button
                hlmBtn
                type="button"
                class="w-full h-11 gap-2.5"
                [disabled]="redirecting()"
                (click)="signInWithGoogle(provider.alias)"
              >
                @if (redirecting()) {
                  <app-spinner [size]="16" />
                  <span>Redirecting to Google…</span>
                } @else {
                  <svg class="h-4 w-4" viewBox="0 0 24 24" aria-hidden="true">
                    <path
                      fill="currentColor"
                      d="M21.35 11.1h-9.18v2.98h5.27c-.23 1.48-1.71 4.35-5.27 4.35-3.17 0-5.76-2.62-5.76-5.85s2.59-5.85 5.76-5.85c1.81 0 3.02.77 3.71 1.43l2.53-2.44C16.79 4.22 14.68 3.3 12.17 3.3 7.1 3.3 3 7.4 3 12.58s4.1 9.28 9.17 9.28c5.29 0 8.8-3.72 8.8-8.96 0-.6-.06-1.06-.14-1.8z"
                    />
                  </svg>
                  <span>Continue with {{ provider.displayName }}</span>
                }
              </button>
            } @else {
              <app-alert tone="warning" title="Google provider unavailable">
                No enabled Google identity provider was found for app
                <code class="font-mono">{{ appSlug }}</code> and client
                <code class="font-mono">{{ clientId }}</code>. Enable the Google provider in the
                Authvane Console and ensure <code class="font-mono">{{ origin }}</code> is in Allowed
                origins.
              </app-alert>
              <button hlmBtn variant="outline" type="button" class="w-full" (click)="loadProviders()">
                Retry
              </button>
            }
          </app-card-content>

          <app-card-footer class="flex flex-col gap-1 border-t pt-4 text-center text-xs text-muted-foreground font-mono">
            <div>Tenant: <span class="text-foreground">{{ tenantSlug }}</span></div>
            <div>Server: <span class="text-foreground">{{ authvaneBaseUrl }}</span></div>
          </app-card-footer>
        </app-card>
      </div>
    </div>
  `,
})
export class LoginComponent implements OnInit {
  private readonly authService = inject(AuthService);
  private readonly route = inject(ActivatedRoute);

  readonly loadingProviders = signal(true);
  readonly redirecting = signal(false);
  readonly errorMessage = signal<string | null>(null);
  readonly googleProvider = signal<IdentityProviderSummary | null>(null);

  readonly appSlug = environment.appSlug;
  readonly tenantSlug = environment.tenantSlug;
  readonly clientId = environment.clientId;
  readonly authvaneBaseUrl = environment.authvaneBaseUrl;
  readonly origin = typeof window !== 'undefined' ? window.location.origin : 'http://localhost:4202';

  ngOnInit(): void {
    const queryError = this.route.snapshot.queryParamMap.get('error');
    if (queryError) {
      this.errorMessage.set(queryError);
    }
    this.loadProviders();
  }

  loadProviders(): void {
    this.loadingProviders.set(true);
    this.authService.listProviders().subscribe({
      next: (providers) => {
        const google =
          (providers || []).find(
            (p) => p.providerType === 'GOOGLE' || p.alias.toLowerCase() === 'google'
          ) || null;
        this.googleProvider.set(google);
        this.loadingProviders.set(false);
      },
      error: () => {
        this.googleProvider.set(null);
        this.loadingProviders.set(false);
      },
    });
  }

  signInWithGoogle(alias: string): void {
    this.errorMessage.set(null);
    this.redirecting.set(true);
    this.authService.startGoogleLogin(alias);
  }
}
