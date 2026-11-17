import { ComponentFixture, TestBed } from '@angular/core/testing';
import { HttpErrorResponse } from '@angular/common/http';
import { PlatformAcceptInvitationComponent } from './platform-accept-invitation.component';
import { PlatformAuthService } from '../../../../services/platform';
import { provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';
import { vi, describe, it, expect, beforeEach, afterEach } from 'vitest';

describe('PlatformAcceptInvitationComponent', () => {
  let fixture: ComponentFixture<PlatformAcceptInvitationComponent>;
  let component: PlatformAcceptInvitationComponent;
  let mockAuthService: {
    acceptInvitation: ReturnType<typeof vi.fn>;
  };

  beforeEach(async () => {
    mockAuthService = {
      acceptInvitation: vi.fn(),
    };

    await TestBed.configureTestingModule({
      imports: [PlatformAcceptInvitationComponent],
      providers: [provideRouter([]), { provide: PlatformAuthService, useValue: mockAuthService }],
    }).compileComponents();
  });

  afterEach(() => {
    window.location.hash = '';
  });

  it('should show error when no token is present in the URL fragment', () => {
    window.location.hash = '';
    fixture = TestBed.createComponent(PlatformAcceptInvitationComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();

    expect(component.noTokenError()).toBe(true);
  });

  it('should extract token from fragment, clear hash, and submit successfully', () => {
    const testToken = 'invitation-secret-token-789';
    window.location.hash = `#token=${testToken}`;
    mockAuthService.acceptInvitation.mockReturnValue(of(void 0));

    fixture = TestBed.createComponent(PlatformAcceptInvitationComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();

    expect(component.noTokenError()).toBe(false);

    component.form.setValue({
      firstName: 'Alice',
      lastName: 'Smith',
      password: 'StrongPassword123!',
      confirmPassword: 'StrongPassword123!',
    });

    component.onSubmit();

    expect(mockAuthService.acceptInvitation).toHaveBeenCalledWith({
      token: testToken,
      firstName: 'Alice',
      lastName: 'Smith',
      password: 'StrongPassword123!',
    });
    expect(component.success()).toBe(true);
  });

  it('should display error message when acceptInvitation fails', () => {
    window.location.hash = '#token=expired-invitation-token';
    mockAuthService.acceptInvitation.mockReturnValue(
      throwError(
        () =>
          new HttpErrorResponse({
            status: 400,
            error: { code: 'invalid_token' },
          }),
      ),
    );

    fixture = TestBed.createComponent(PlatformAcceptInvitationComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();

    component.form.setValue({
      firstName: 'Alice',
      lastName: 'Smith',
      password: 'StrongPassword123!',
      confirmPassword: 'StrongPassword123!',
    });

    component.onSubmit();

    expect(component.success()).toBe(false);
    expect(component.errorMessage()).toBe(
      'This link is invalid or has expired. Please request a new one.',
    );
  });
});
