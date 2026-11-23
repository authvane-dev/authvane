import { ComponentFixture, TestBed } from '@angular/core/testing';
import { PlatformLoginComponent } from './platform-login.component';
import { PlatformAuthService } from '../../../../services/platform';
import { SessionStore } from '../../../../core/auth/session-store';
import { routes } from '../../../../app.routes';
import { Router, provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { vi, describe, it, expect, beforeEach } from 'vitest';
import { BASE_PATH } from '../../../../core/api';

describe('PlatformLoginComponent Navigation Integration', () => {
  let component: PlatformLoginComponent;
  let fixture: ComponentFixture<PlatformLoginComponent>;
  let router: Router;
  let sessionStore: SessionStore;
  let mockAuthService: {
    login: ReturnType<typeof vi.fn>;
  };

  beforeEach(async () => {
    mockAuthService = {
      login: vi.fn(),
    };

    await TestBed.configureTestingModule({
      imports: [PlatformLoginComponent],
      providers: [
        provideRouter(routes),
        { provide: BASE_PATH, useValue: 'http://localhost:8080' },
        { provide: PlatformAuthService, useValue: mockAuthService },
      ],
    }).compileComponents();

    router = TestBed.inject(Router);
    sessionStore = TestBed.inject(SessionStore);
    sessionStore.clearAllSessions();

    fixture = TestBed.createComponent(PlatformLoginComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('should navigate to /admin/apps when platform session is set and returnUrl is not set', async () => {
    mockAuthService.login.mockImplementation(() => {
      sessionStore.setPlatformSession('access-token', 'refresh-token');
      return of({
        accessToken: 'access-token',
        refreshToken: 'refresh-token',
      });
    });

    component.loginForm.setValue({
      email: 'admin@example.com',
      password: 'password123',
    });

    component.onSubmit();
    await fixture.whenStable();

    expect(router.url).toBe('/admin/apps');
  });

  it('should display error message inside role="alert" element when errorMessage is set', () => {
    component.errorMessage.set('Invalid credentials provided');
    fixture.detectChanges();

    const alertEl = fixture.nativeElement.querySelector('[role="alert"]');
    expect(alertEl).toBeTruthy();
    expect(alertEl.textContent).toContain('Invalid credentials provided');
  });
});
