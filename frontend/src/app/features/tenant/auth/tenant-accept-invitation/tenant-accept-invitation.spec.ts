import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { ActivatedRoute } from '@angular/router';
import { of } from 'rxjs';
import { vi, describe, it, expect, beforeEach, afterEach } from 'vitest';
import { TenantAcceptInvitationComponent } from './tenant-accept-invitation.component';
import { TenantAuthService } from '../../../../services/tenant';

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
    acceptInvitation: ReturnType<typeof vi.fn>;
  };

  beforeEach(async () => {
    window.location.hash = '#token=sample-invite-token-456';
    mockAppAuthService = {
      acceptInvitation: vi.fn(),
    };

    await TestBed.configureTestingModule({
      imports: [TenantAcceptInvitationComponent],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: ActivatedRoute, useValue: activatedRouteMock },
        { provide: TenantAuthService, useValue: mockAppAuthService },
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
    mockAppAuthService.acceptInvitation.mockReturnValue(of({}));

    component.form.patchValue({
      firstName: 'Alice',
      lastName: 'Wonderland',
      password: 'SecurePassword123!',
      confirmPassword: 'SecurePassword123!',
    });

    component.onSubmit();
    fixture.detectChanges();

    expect(mockAppAuthService.acceptInvitation).toHaveBeenCalledWith('test-portal', {
      token: 'sample-invite-token-456',
      firstName: 'Alice',
      lastName: 'Wonderland',
      password: 'SecurePassword123!',
    });
    expect(component.success()).toBe(true);

    const el: HTMLElement = fixture.nativeElement;
    expect(el.textContent).toContain(
      'Your invitation has been accepted. You can now sign in to the console.',
    );
  });
});
