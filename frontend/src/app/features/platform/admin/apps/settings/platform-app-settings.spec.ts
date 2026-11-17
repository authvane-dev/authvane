import { ComponentFixture, TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { vi } from 'vitest';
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
    updateApp: ReturnType<typeof vi.fn>;
    disableApp: ReturnType<typeof vi.fn>;
    enableApp: ReturnType<typeof vi.fn>;
  };
  let toast: { show: ReturnType<typeof vi.fn> };

  const initialApp: AppResponse = {
    id: 'app-1',
    name: 'Test App',
    slug: 'test-app',
    status: 'ACTIVE' as any,
    primaryOwner: true,
    verifyEmailUrl: 'https://app.example.com/verify-email',
    resetPasswordUrl: 'https://app.example.com/reset-password',
    acceptInvitationUrl: 'https://app.example.com/accept-invitation',
  };

  beforeEach(async () => {
    appService = {
      updateApp: vi.fn().mockReturnValue(of({ ...initialApp, name: 'Updated App' })),
      disableApp: vi.fn().mockReturnValue(of(void 0)),
      enableApp: vi.fn().mockReturnValue(of(void 0)),
    };
    toast = { show: vi.fn() };

    await TestBed.configureTestingModule({
      imports: [PlatformAppSettingsComponent],
      providers: [
        AppDetailStore,
        { provide: PlatformAppService, useValue: appService },
        { provide: ToastService, useValue: toast },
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
    const control = component.settingsForm.controls.verifyEmailUrl;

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

  it('3. forgot password url replaces trailing /reset-password with /forgot-password without hash fragment', () => {
    component.settingsForm.controls.resetPasswordUrl.setValue(
      'https://app.example.com/reset-password',
    );
    expect(component.forgotPasswordUrl()).toBe('https://app.example.com/forgot-password');
  });

  it('4. non-primary owner user does not see disable application section', () => {
    store.setApp({ ...initialApp, primaryOwner: false });
    fixture.detectChanges();

    const element: HTMLElement = fixture.nativeElement;
    expect(element.textContent).not.toContain('Disable application');
  });
});
