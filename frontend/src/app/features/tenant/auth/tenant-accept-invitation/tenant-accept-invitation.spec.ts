import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { ActivatedRoute } from '@angular/router';
import { of } from 'rxjs';
import { vi, describe, it, expect, beforeEach, afterEach } from 'vitest';
import { TenantAcceptInvitationComponent } from './tenant-accept-invitation.component';
import { AppAuthService } from '../../../../core/api/api/app-auth.service';

describe('TenantAcceptInvitationComponent', () => {
  const activatedRouteMock = {
    snapshot: {
      paramMap: {
        get: (key: string) => (key === 'appSlug' ? 'test-portal' : null),
      },
    },
  };

  let component: TenantAcceptInvitationComponent;
  let fixture: ComponentFixture<TenantAcceptInvitationComponent>;
  let mockAppAuthService: {
    appAcceptInvitation: ReturnType<typeof vi.fn>;
  };

  beforeEach(async () => {
    window.location.hash = '#token=sample-invite-token-456';
    mockAppAuthService = {
      appAcceptInvitation: vi.fn(),
    };

    await TestBed.configureTestingModule({
      imports: [TenantAcceptInvitationComponent],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: ActivatedRoute, useValue: activatedRouteMock },
        { provide: AppAuthService, useValue: mockAppAuthService },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(TenantAcceptInvitationComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  afterEach(() => {
    window.location.hash = '';
  });

  it('should extract token from fragment and set appSlug', () => {
    expect(component.token).toBe('sample-invite-token-456');
    expect(component.appSlug()).toBe('test-portal');
    expect(component.noTokenError()).toBe(false);
  });

  it('should submit invitation acceptance and display completion message', () => {
    mockAppAuthService.appAcceptInvitation.mockReturnValue(of({}));

    component.form.patchValue({
      firstName: 'Alice',
      lastName: 'Wonderland',
      password: 'SecurePassword123!',
      confirmPassword: 'SecurePassword123!',
    });

    component.onSubmit();
    fixture.detectChanges();

    expect(mockAppAuthService.appAcceptInvitation).toHaveBeenCalledWith('test-portal', {
      token: 'sample-invite-token-456',
      firstName: 'Alice',
      lastName: 'Wonderland',
      password: 'SecurePassword123!',
    });
    expect(component.success()).toBe(true);

    const el: HTMLElement = fixture.nativeElement;
    expect(el.textContent).toContain(
      'Operation completed. You may now return to your application.',
    );
  });
});
