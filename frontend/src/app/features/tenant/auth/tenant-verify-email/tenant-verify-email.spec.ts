import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute } from '@angular/router';
import { of } from 'rxjs';
import { vi, describe, it, expect, beforeEach, afterEach } from 'vitest';
import { TenantVerifyEmailComponent } from './tenant-verify-email.component';
import { TenantAuthService } from '../../../../services/tenant';

describe('TenantVerifyEmailComponent', () => {
  const activatedRouteMock = {
    snapshot: {
      paramMap: {
        get: (key: string) => (key === 'appSlug' ? 'test-portal' : null),
      },
    },
  };

  let component: TenantVerifyEmailComponent;
  let fixture: ComponentFixture<TenantVerifyEmailComponent>;
  let mockAppAuthService: {
    verifyEmail: ReturnType<typeof vi.fn>;
  };

  beforeEach(async () => {
    window.location.hash = '#token=sample-verify-token-789';
    mockAppAuthService = {
      verifyEmail: vi.fn().mockReturnValue(of({})),
    };

    await TestBed.configureTestingModule({
      imports: [TenantVerifyEmailComponent],
      providers: [
        { provide: ActivatedRoute, useValue: activatedRouteMock },
        { provide: TenantAuthService, useValue: mockAppAuthService },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(TenantVerifyEmailComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  afterEach(() => {
    window.location.hash = '';
  });

  it('should extract token from fragment, call API, and display completion message', () => {
    expect(mockAppAuthService.verifyEmail).toHaveBeenCalledWith('test-portal', {
      token: 'sample-verify-token-789',
    });
    expect(component.appSlug()).toBe('test-portal');
    expect(component.success()).toBe(true);

    const el: HTMLElement = fixture.nativeElement;
    expect(el.textContent).toContain(
      'Your email address has been verified. You can now return to your application.',
    );
  });
});
