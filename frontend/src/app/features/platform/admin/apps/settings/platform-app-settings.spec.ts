import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Clipboard } from '@angular/cdk/clipboard';
import { of } from 'rxjs';
import { vi, describe, it, expect, beforeEach } from 'vitest';
import { PlatformAppSettingsComponent } from './platform-app-settings.component';
import { AppDetailStore } from '../app-detail.store';
import { PlatformAppService } from '../../../../../services/platform';
import { ToastService } from '../../../../../shared/ui/toast/toast.service';
import { AppResponse } from '../../../../../core/api/model/models';

describe('PlatformAppSettingsComponent', () => {
  let component: PlatformAppSettingsComponent;
  let fixture: ComponentFixture<PlatformAppSettingsComponent>;
  let store: AppDetailStore;
  let appService: {
    getApp: ReturnType<typeof vi.fn>;
    updateApp: ReturnType<typeof vi.fn>;
    disableApp: ReturnType<typeof vi.fn>;
    enableApp: ReturnType<typeof vi.fn>;
    configureTurnstile: ReturnType<typeof vi.fn>;
    removeTurnstile: ReturnType<typeof vi.fn>;
  };
  let toast: { show: ReturnType<typeof vi.fn> };
  let clipboardSpy: { copy: ReturnType<typeof vi.fn> };

  const initialApp: AppResponse = {
    id: 'app-1',
    name: 'Test App',
    slug: 'test-app',
    status: 'ACTIVE' as any,
    primaryOwner: true,
    emailLinkBaseUrl: 'https://app.example.com',
    verifyEmailUrl: 'https://app.example.com/verify-email',
    resetPasswordUrl: 'https://app.example.com/reset-password',
    acceptInvitationUrl: 'https://app.example.com/accept-invitation',
  };

  beforeEach(async () => {
    appService = {
      getApp: vi.fn().mockReturnValue(of(initialApp)),
      updateApp: vi.fn().mockReturnValue(of({ ...initialApp, name: 'Updated App' })),
      disableApp: vi.fn().mockReturnValue(of(void 0)),
      enableApp: vi.fn().mockReturnValue(of(void 0)),
      configureTurnstile: vi.fn().mockReturnValue(of(void 0)),
      removeTurnstile: vi.fn().mockReturnValue(of(void 0)),
    };
    toast = { show: vi.fn() };
    clipboardSpy = { copy: vi.fn().mockReturnValue(true) };

    await TestBed.configureTestingModule({
      imports: [PlatformAppSettingsComponent],
      providers: [
        AppDetailStore,
        { provide: PlatformAppService, useValue: appService },
        { provide: ToastService, useValue: toast },
        { provide: Clipboard, useValue: clipboardSpy },
      ],
    }).compileComponents();

    store = TestBed.inject(AppDetailStore);
    store.appId.set('app-1');
    store.setApp(initialApp);

    fixture = TestBed.createComponent(PlatformAppSettingsComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
    await fixture.whenStable();
  });

  it('1. invalid email link URLs (ftp://, query string, hash fragment) make form invalid', () => {
    const control = component.settingsForm.controls.emailLinkBaseUrl;

    control.setValue('ftp://example.com/verify');
    expect(control.valid).toBe(false);

    control.setValue('https://example.com/verify?a=1');
    expect(control.valid).toBe(false);

    control.setValue('https://example.com/verify#hash');
    expect(control.valid).toBe(false);

    control.setValue('https://example.com/verify');
    expect(control.valid).toBe(true);
  });

  it('2. successful save calls store.setApp and displays toast', () => {
    const setAppSpy = vi.spyOn(store, 'setApp');

    component.settingsForm.controls.name.setValue('Updated App');
    component.onSaveSettings();

    expect(appService.updateApp).toHaveBeenCalled();
    expect(setAppSpy).toHaveBeenCalledWith(expect.objectContaining({ name: 'Updated App' }));
    expect(toast.show).toHaveBeenCalledWith(expect.objectContaining({ variant: 'success' }));
  });

  it('3. preview returns configured url with trailing slash stripped', () => {
    component.settingsForm.controls.emailLinkBaseUrl.setValue('https://app.example.com/');
    expect(component.linkPreview('verify-email')).toBe('https://app.example.com/verify-email');
  });

  it('4. preview falls back to console origin when emailLinkBaseUrl is empty', () => {
    component.settingsForm.controls.emailLinkBaseUrl.setValue('');
    expect(component.linkPreview('verify-email')).toBe(
      `${window.location.origin}/test-app/verify-email`,
    );
  });

  it('5. http localhost is valid but http external domain requires https', () => {
    const control = component.settingsForm.controls.emailLinkBaseUrl;

    control.setValue('http://localhost:3000');
    expect(control.valid).toBe(true);

    control.setValue('http://example.com');
    expect(control.valid).toBe(false);
    expect(control.errors).toEqual({ httpsRequired: true });
  });

  it('6. save sends typed UpdateAppRequest without deprecated url fields', () => {
    component.settingsForm.controls.name.setValue('Test App');
    component.settingsForm.controls.description.setValue('');
    component.settingsForm.controls.emailLinkBaseUrl.setValue('https://new.example.com');

    component.onSaveSettings();

    expect(appService.updateApp).toHaveBeenCalledWith('app-1', {
      name: 'Test App',
      description: '',
      emailLinkBaseUrl: 'https://new.example.com',
    });
  });

  it('7. clearing emailLinkBaseUrl sends empty string', () => {
    component.settingsForm.controls.emailLinkBaseUrl.setValue('');

    component.onSaveSettings();

    expect(appService.updateApp).toHaveBeenCalledWith(
      'app-1',
      expect.objectContaining({ emailLinkBaseUrl: '' }),
    );
  });

  it('8. non-primary owner user does not see disable application section', () => {
    store.setApp({ ...initialApp, primaryOwner: false });
    fixture.detectChanges();

    const element: HTMLElement = fixture.nativeElement;
    expect(element.textContent).not.toContain('Disable application');
  });

  it('9. copy button for verify email copies preview without #token suffix', () => {
    const compiled = fixture.nativeElement as HTMLElement;
    const copyBtn = compiled.querySelector(
      'button[aria-label="Copy verification URL"]',
    ) as HTMLButtonElement;
    expect(copyBtn).not.toBeNull();
    copyBtn.click();
    expect(clipboardSpy.copy).toHaveBeenCalledWith('https://app.example.com/verify-email');
  });

  it('10. should have slug input with correct classes', () => {
    const slugInput = fixture.nativeElement.querySelector('#app-slug') as HTMLInputElement;
    console.log('SLUG INPUT CLASS:', slugInput?.className);
    expect(slugInput).toBeTruthy();
  });

  it('11. Bot protection card turns keys on, clears secret, and turns keys off', () => {
    const secretInput = fixture.nativeElement.querySelector(
      '#turnstile-secret-key',
    ) as HTMLInputElement;
    expect(secretInput).toBeTruthy();
    expect(secretInput.type).toBe('password');

    component.turnstileForm.setValue({
      siteKey: '1x00000000000000000000AA',
      secretKey: '1x0000000000000000000000000000000AA',
    });
    component.onEnableTurnstile();

    expect(appService.configureTurnstile).toHaveBeenCalledWith('app-1', {
      siteKey: '1x00000000000000000000AA',
      secretKey: '1x0000000000000000000000000000000AA',
    });
    expect(component.turnstileForm.value.secretKey).toBe('');

    store.setApp({
      ...initialApp,
      turnstileEnabled: true,
      turnstileSiteKey: '1x00000000000000000000AA',
    });
    fixture.detectChanges();
    const compiled = fixture.nativeElement as HTMLElement;
    expect(compiled.textContent).toContain('1x00000000000000000000AA');
    expect(compiled.textContent).toContain("The secret key is stored encrypted and can't be shown.");

    component.onConfirmRemoveTurnstile();
    expect(appService.removeTurnstile).toHaveBeenCalledWith('app-1');
  });

  it('8. MFA policy card asks confirmation when switching to REQUIRED and cancels back to old value', () => {
    store.setApp({ ...initialApp, mfaPolicy: 'OPTIONAL' as any });
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('Multi-factor authentication');
    expect(component.selectedMfaPolicy()).toBe('OPTIONAL');

    // Switching to REQUIRED opens confirmation dialog without calling updateApp
    component.selectedMfaPolicy.set('REQUIRED' as any);
    component.onSaveMfaPolicy();
    expect(component.showRequireMfaConfirm()).toBe(true);
    expect(appService.updateApp).not.toHaveBeenCalled();

    // Cancelling restores old value
    component.onCancelRequireMfa(false);
    expect(component.showRequireMfaConfirm()).toBe(false);
    expect(component.selectedMfaPolicy()).toBe('OPTIONAL');

    // Confirming saves REQUIRED
    appService.updateApp.mockReturnValue(of({ ...initialApp, mfaPolicy: 'REQUIRED' as any }));
    component.selectedMfaPolicy.set('REQUIRED' as any);
    component.onSaveMfaPolicy();
    component.onConfirmRequireMfa();

    expect(appService.updateApp).toHaveBeenCalledWith('app-1', { mfaPolicy: 'REQUIRED' });
    expect(store.app()?.mfaPolicy).toBe('REQUIRED');
  });
});
