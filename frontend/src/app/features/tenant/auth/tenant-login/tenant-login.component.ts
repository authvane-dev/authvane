import { Component, OnInit, inject, input, signal, viewChild } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { TenantAuthService } from '../../../../services/tenant';
import { SessionStore } from '../../../../core/auth/session-store';
import { consoleClientId } from '../../../../core/auth/console-client';
import { problemMessage } from '../../../../core/errors/problem-message';
import { getTurnstileSiteKey } from '../../../../../environments/environment';
import { TurnstileComponent } from '../../../../shared/turnstile/turnstile.component';
import {
  AlertComponent,
  ButtonDirective,
  InputDirective,
  LabelDirective,
  FormFieldComponent,
  PasswordToggleComponent,
  SpinnerComponent,
} from '../../../../shared/ui';

@Component({
  selector: 'app-tenant-login',
  standalone: true,
  imports: [
    ReactiveFormsModule,
    RouterLink,
    AlertComponent,
    ButtonDirective,
    InputDirective,
    LabelDirective,
    FormFieldComponent,
    PasswordToggleComponent,
    SpinnerComponent,
    TurnstileComponent,
  ],
  templateUrl: './tenant-login.component.html',
})
export class TenantLoginComponent implements OnInit {
  private fb = inject(FormBuilder);
  private route = inject(ActivatedRoute);
  private router = inject(Router);
  private tenantAuthService = inject(TenantAuthService);
  private sessionStore = inject(SessionStore);

  readonly appSlug = input.required<string>();
  loading = signal(false);
  errorMessage = signal<string | null>(null);
  turnstileToken = signal<string | null>(null);
  turnstileError = signal<string | null>(null);
  readonly turnstileEnabled = () => getTurnstileSiteKey().length > 0;
  private readonly turnstile = viewChild(TurnstileComponent);

  form = this.fb.group({
    email: ['', [Validators.required, Validators.email]],
    password: ['', [Validators.required]],
  });

  ngOnInit(): void {
    const errorParam = this.route.snapshot.queryParamMap.get('error');
    if (errorParam === 'forbidden') {
      this.errorMessage.set('Access forbidden: Tenant Manager privileges required.');
    }
  }

  onSubmit(): void {
    if (
      this.form.invalid ||
      this.loading() ||
      (this.turnstileEnabled() && !this.turnstileToken())
    ) {
      return;
    }

    const slug = this.appSlug();
    const email = this.form.value.email!.trim().toLowerCase();
    const password = this.form.value.password!;
    const clientId = consoleClientId(slug);
    const turnstileToken = this.turnstileToken() || undefined;

    this.loading.set(true);
    this.errorMessage.set(null);

    this.tenantAuthService
      .login(slug, { email, password, clientId, ...(turnstileToken ? { turnstileToken } : {}) })
      .subscribe({
      next: (tokens) => {
        if (!tokens.accessToken) {
          this.loading.set(false);
          this.errorMessage.set('Authentication failed: no access token returned.');
          return;
        }

        // Store session temporarily to execute me() request
        this.sessionStore.setAppSession(slug, tokens.accessToken, tokens.refreshToken);
        this.sessionStore.setActiveScope({ kind: 'app', appSlug: slug });

        this.tenantAuthService.getMe().subscribe({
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
              this.errorMessage.set(
                'You do not have permission to access this management console.',
              );
            }
          },
          error: () => {
            this.loading.set(false);
            this.sessionStore.clearAppSession(slug);
            this.errorMessage.set('Failed to verify tenant manager permissions.');
          },
        });
      },
      error: (err) => {
        this.loading.set(false);
        this.turnstile()?.reset();
        this.errorMessage.set(problemMessage(err, 'Invalid email or password.'));
      },
    });
  }
}
