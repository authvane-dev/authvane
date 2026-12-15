import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { environment } from '../../../../../environments/environment';
import { PlatformAuthService } from '../../../../services/platform';
import { PlatformForgotPasswordComponent } from './platform-forgot-password.component';

describe('PlatformForgotPasswordComponent', () => {
  let fixture: ComponentFixture<PlatformForgotPasswordComponent>;
  let component: PlatformForgotPasswordComponent;
  let mockAuthService: {
    forgotPassword: ReturnType<typeof vi.fn>;
  };

  beforeEach(async () => {
    mockAuthService = {
      forgotPassword: vi.fn(),
    };

    await TestBed.configureTestingModule({
      imports: [PlatformForgotPasswordComponent],
      providers: [provideRouter([]), { provide: PlatformAuthService, useValue: mockAuthService }],
    }).compileComponents();

    fixture = TestBed.createComponent(PlatformForgotPasswordComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  afterEach(() => {
    environment.emailDeliveryEnabled = true;
  });

  it('shows server log notice after submit when emailDeliveryEnabled is false', () => {
    environment.emailDeliveryEnabled = false;
    mockAuthService.forgotPassword.mockReturnValue(of(void 0));

    component.form.setValue({ email: 'admin@example.com' });
    component.onSubmit();
    fixture.detectChanges();

    const el = fixture.nativeElement as HTMLElement;
    expect(el.textContent).toContain(
      'Email delivery is not configured on this server. If the account exists, the reset link was written to the Authvane backend log.',
    );
  });

  it('shows inbox notice after submit when emailDeliveryEnabled is true', () => {
    environment.emailDeliveryEnabled = true;
    mockAuthService.forgotPassword.mockReturnValue(of(void 0));

    component.form.setValue({ email: 'admin@example.com' });
    component.onSubmit();
    fixture.detectChanges();

    const el = fixture.nativeElement as HTMLElement;
    expect(el.textContent).toContain('Check your inbox');
  });
});
