import { Component, computed, effect, inject, input, model, output, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { startWith } from 'rxjs';
import { PlatformAppService } from '../../../../../services/platform';
import { problemMessage } from '../../../../../core/errors/problem-message';
import {
  AlertComponent,
  BadgeDirective,
  ButtonDirective,
  CopyButtonComponent,
  DialogComponent,
  FormErrorComponent,
  FormFieldComponent,
  FormHintComponent,
  InputDirective,
  LabelDirective,
  SwitchComponent,
} from '../../../../../shared/ui';
import {
  CreateIdentityProviderRequest,
  CreateIdentityProviderRequestProviderTypeEnum,
  IdentityProviderResponse,
  UpdateIdentityProviderRequest,
} from '../../../../../core/api/model/models';

export type IdentityProviderFormSubmission =
  | { mode: 'create'; request: CreateIdentityProviderRequest }
  | { mode: 'edit'; request: UpdateIdentityProviderRequest };

const ALIAS_PATTERN = /^[a-z0-9](?:[a-z0-9-]{0,48}[a-z0-9])?$/;
const GOOGLE_ISSUER = 'https://accounts.google.com';

@Component({
  selector: 'app-identity-provider-form-dialog',
  standalone: true,
  imports: [
    ReactiveFormsModule,
    DialogComponent,
    ButtonDirective,
    BadgeDirective,
    CopyButtonComponent,
    InputDirective,
    LabelDirective,
    FormFieldComponent,
    FormErrorComponent,
    FormHintComponent,
    SwitchComponent,
    AlertComponent,
  ],
  templateUrl: './identity-provider-form-dialog.component.html',
})
export class IdentityProviderFormDialogComponent {
  private readonly appService = inject(PlatformAppService);

  readonly open = model<boolean>(false);
  readonly mode = input<'create' | 'edit'>('create');
  readonly provider = input<IdentityProviderResponse | null>(null);
  readonly appId = input<string>('');
  readonly appSlug = input<string>('');
  readonly busy = input<boolean>(false);
  readonly errorMessage = input<string | null>(null);

  readonly submitted = output<IdentityProviderFormSubmission>();

  private readonly fb = new FormBuilder();

  readonly replacingSecret = signal<boolean>(false);
  readonly enabledControl = signal<boolean>(true);
  readonly discoveryBusy = signal<boolean>(false);
  readonly discoveryError = signal<string | null>(null);

  readonly form = this.fb.group({
    providerType: [
      CreateIdentityProviderRequestProviderTypeEnum.Oidc as 'GOOGLE' | 'OIDC',
      [Validators.required],
    ],
    displayName: ['', [Validators.required, Validators.maxLength(150)]],
    alias: ['', [Validators.required, Validators.maxLength(50), Validators.pattern(ALIAS_PATTERN)]],
    issuer: ['', [Validators.required, Validators.maxLength(500)]],
    authorizationEndpoint: ['', [Validators.required, Validators.maxLength(500)]],
    tokenEndpoint: ['', [Validators.required, Validators.maxLength(500)]],
    jwksUri: ['', [Validators.required, Validators.maxLength(500)]],
    endSessionEndpoint: ['', [Validators.maxLength(500)]],
    clientId: ['', [Validators.required, Validators.maxLength(255)]],
    clientSecret: ['', [Validators.maxLength(1000)]],
    scopes: ['openid email profile', [Validators.maxLength(500)]],
    emailVerifiedClaim: ['email_verified', [Validators.required, Validators.maxLength(100)]],
  });

  private readonly aliasValue = toSignal(
    this.form.get('alias')!.valueChanges.pipe(startWith(this.form.get('alias')!.value)),
    { initialValue: '' },
  );

  readonly callbackUrl = computed(() => {
    const existing = this.provider();
    if (this.mode() === 'edit' && existing?.callbackUrl) {
      return existing.callbackUrl;
    }
    const slug = this.appSlug() || '<app-slug>';
    const alias = (this.aliasValue() || '').trim() || '<alias>';
    const origin =
      typeof window !== 'undefined' && window.location?.origin ? window.location.origin : '';
    return `${origin}/v1/${slug}/auth/federated/${alias}/callback`;
  });

  constructor() {
    effect(() => {
      const p = this.provider();
      const m = this.mode();
      const isOpen = this.open();

      if (!isOpen) return;

      this.replacingSecret.set(false);
      this.discoveryError.set(null);
      if (m === 'edit' && p) {
        this.form.get('alias')?.disable();
        this.form.get('providerType')?.disable();
        this.form.reset({
          providerType: (p.providerType as 'GOOGLE' | 'OIDC') || 'OIDC',
          displayName: p.displayName || '',
          alias: p.alias || '',
          issuer: p.issuer || '',
          authorizationEndpoint: p.authorizationEndpoint || '',
          tokenEndpoint: p.tokenEndpoint || '',
          jwksUri: p.jwksUri || '',
          endSessionEndpoint: p.endSessionEndpoint || '',
          clientId: p.clientId || '',
          clientSecret: '',
          scopes: p.scopes || 'openid email profile',
          emailVerifiedClaim: p.emailVerifiedClaim || 'email_verified',
        });
        this.enabledControl.set(!!p.enabled);
      } else if (m === 'create') {
        this.form.get('alias')?.enable();
        this.form.get('providerType')?.enable();
        this.form.reset({
          providerType: 'OIDC',
          displayName: '',
          alias: '',
          issuer: '',
          authorizationEndpoint: '',
          tokenEndpoint: '',
          jwksUri: '',
          endSessionEndpoint: '',
          clientId: '',
          clientSecret: '',
          scopes: 'openid email profile',
          emailVerifiedClaim: 'email_verified',
        });
        this.enabledControl.set(true);
      }
    });
  }

  applyTemplate(template: 'GOOGLE' | 'OIDC'): void {
    if (this.mode() !== 'create') return;

    if (template === 'GOOGLE') {
      this.form.patchValue({
        providerType: 'GOOGLE',
        issuer: GOOGLE_ISSUER,
        alias: 'google',
        displayName: this.form.get('displayName')?.value?.trim() ? this.form.get('displayName')?.value : 'Google',
        scopes: 'openid email profile',
        emailVerifiedClaim: 'email_verified',
      });
    } else {
      const current = this.form.getRawValue();
      this.form.patchValue({
        providerType: 'OIDC',
        issuer: current.issuer === GOOGLE_ISSUER ? '' : current.issuer,
        alias: current.alias === 'google' ? '' : current.alias,
        displayName: current.displayName === 'Google' ? '' : current.displayName,
        scopes: current.scopes || 'openid email profile',
        emailVerifiedClaim: current.emailVerifiedClaim || 'email_verified',
      });
    }
  }

  startReplaceSecret(): void {
    this.replacingSecret.set(true);
    this.form.patchValue({ clientSecret: '' });
  }

  cancelReplaceSecret(): void {
    this.replacingSecret.set(false);
    this.form.patchValue({ clientSecret: '' });
  }

  loadFromDiscovery(): void {
    const appId = this.appId();
    const issuer = (this.form.get('issuer')?.value || '').trim();
    if (!appId || !issuer) return;

    this.discoveryBusy.set(true);
    this.discoveryError.set(null);
    this.appService.discoverIdentityProvider(appId, { issuer }).subscribe({
      next: (res) => {
        this.discoveryBusy.set(false);
        this.form.patchValue({
          issuer: res.issuer || issuer,
          authorizationEndpoint: res.authorizationEndpoint || '',
          tokenEndpoint: res.tokenEndpoint || '',
          jwksUri: res.jwksUri || '',
          endSessionEndpoint: res.endSessionEndpoint || '',
        });
      },
      error: (err) => {
        this.discoveryBusy.set(false);
        const detail =
          err?.error && typeof err.error.detail === 'string' ? err.error.detail : null;
        this.discoveryError.set(detail || problemMessage(err, 'Could not load the discovery document.'));
      },
    });
  }

  onSubmit(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }

    const raw = this.form.getRawValue();
    const endSession = raw.endSessionEndpoint?.trim();
    const scopes = raw.scopes?.trim() || 'openid email profile';
    const emailVerifiedClaim = raw.emailVerifiedClaim?.trim() || 'email_verified';
    const secret = raw.clientSecret?.trim();

    if (this.mode() === 'create') {
      const request: CreateIdentityProviderRequest = {
        alias: raw.alias!.trim(),
        displayName: raw.displayName!.trim(),
        providerType: raw.providerType as CreateIdentityProviderRequestProviderTypeEnum,
        issuer: raw.issuer!.trim(),
        authorizationEndpoint: raw.authorizationEndpoint!.trim(),
        tokenEndpoint: raw.tokenEndpoint!.trim(),
        jwksUri: raw.jwksUri!.trim(),
        clientId: raw.clientId!.trim(),
        scopes,
        emailVerifiedClaim,
        enabled: this.enabledControl(),
        ...(endSession ? { endSessionEndpoint: endSession } : {}),
        ...(secret ? { clientSecret: secret } : {}),
      };
      this.submitted.emit({ mode: 'create', request });
    } else {
      const request: UpdateIdentityProviderRequest = {
        displayName: raw.displayName!.trim(),
        issuer: raw.issuer!.trim(),
        authorizationEndpoint: raw.authorizationEndpoint!.trim(),
        tokenEndpoint: raw.tokenEndpoint!.trim(),
        jwksUri: raw.jwksUri!.trim(),
        endSessionEndpoint: endSession || '',
        clientId: raw.clientId!.trim(),
        scopes,
        emailVerifiedClaim,
        enabled: this.enabledControl(),
      };
      if (this.replacingSecret() && secret) {
        request.clientSecret = secret;
      }
      this.submitted.emit({ mode: 'edit', request });
    }
  }
}
