import { ComponentFixture, TestBed } from '@angular/core/testing';
import { describe, it, expect, beforeEach, vi } from 'vitest';
import { IdentityProviderFormDialogComponent } from './identity-provider-form-dialog.component';
import {
  IdentityProviderResponse,
  IdentityProviderResponseProviderTypeEnum,
} from '../../../../../core/api/model/models';

describe('IdentityProviderFormDialogComponent', () => {
  let component: IdentityProviderFormDialogComponent;
  let fixture: ComponentFixture<IdentityProviderFormDialogComponent>;

  const existingProvider: IdentityProviderResponse = {
    id: 'idp-1',
    appId: 'app-1',
    alias: 'google',
    displayName: 'Google Workspace',
    providerType: IdentityProviderResponseProviderTypeEnum.Google,
    issuer: 'https://accounts.google.com',
    authorizationEndpoint: 'https://accounts.google.com/o/oauth2/v2/auth',
    tokenEndpoint: 'https://oauth2.googleapis.com/token',
    jwksUri: 'https://www.googleapis.com/oauth2/v3/certs',
    endSessionEndpoint: '',
    clientId: 'client-123',
    clientSecretSet: true,
    scopes: 'openid email profile',
    emailVerifiedClaim: 'email_verified',
    enabled: true,
    linkedUserCount: 0,
    callbackUrl: 'https://auth.example.com/v1/my-app/auth/federated/google/callback',
  };

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [IdentityProviderFormDialogComponent],
    }).compileComponents();

    fixture = TestBed.createComponent(IdentityProviderFormDialogComponent);
    component = fixture.componentInstance;
    fixture.componentRef.setInput('appSlug', 'my-app');
    fixture.componentRef.setInput('open', true);
    fixture.detectChanges();
  });

  it('defaults emailVerifiedClaim to email_verified and prefills Google template', () => {
    expect(component.form.get('emailVerifiedClaim')?.value).toBe('email_verified');

    component.applyTemplate('GOOGLE');
    fixture.detectChanges();

    expect(component.form.get('providerType')?.value).toBe('GOOGLE');
    expect(component.form.get('issuer')?.value).toBe('https://accounts.google.com');
    expect(component.form.get('alias')?.value).toBe('google');
    expect(component.form.get('emailVerifiedClaim')?.value).toBe('email_verified');
  });

  it('switches to Custom OIDC template keeping emailVerifiedClaim default', () => {
    component.applyTemplate('GOOGLE');
    component.applyTemplate('OIDC');
    fixture.detectChanges();

    expect(component.form.get('providerType')?.value).toBe('OIDC');
    expect(component.form.get('alias')?.value).toBe('');
    expect(component.form.get('issuer')?.value).toBe('');
    expect(component.form.get('emailVerifiedClaim')?.value).toBe('email_verified');
  });

  it('never populates stored secret in edit mode and omits clientSecret when unchanged', () => {
    fixture.componentRef.setInput('mode', 'edit');
    fixture.componentRef.setInput('provider', existingProvider);
    fixture.detectChanges();

    expect(component.form.get('alias')?.disabled).toBe(true);
    expect(component.form.get('clientSecret')?.value).toBe('');
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('Secret is set');

    const emitSpy = vi.fn();
    component.submitted.subscribe(emitSpy);

    component.form.patchValue({ displayName: 'Google Updated' });
    component.onSubmit();

    expect(emitSpy).toHaveBeenCalledTimes(1);
    const payload = emitSpy.mock.calls[0][0];
    expect(payload.mode).toBe('edit');
    expect('clientSecret' in payload.request).toBe(false);
    expect(payload.request.displayName).toBe('Google Updated');
  });

  it('includes clientSecret when Replace is activated and a new secret is typed', () => {
    fixture.componentRef.setInput('mode', 'edit');
    fixture.componentRef.setInput('provider', existingProvider);
    fixture.detectChanges();

    component.startReplaceSecret();
    component.form.patchValue({ clientSecret: 'new-secret-value' });

    const emitSpy = vi.fn();
    component.submitted.subscribe(emitSpy);
    component.onSubmit();

    const payload = emitSpy.mock.calls[0][0];
    expect(payload.request.clientSecret).toBe('new-secret-value');
  });
});
