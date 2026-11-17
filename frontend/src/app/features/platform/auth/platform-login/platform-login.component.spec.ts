import { ComponentFixture, TestBed } from '@angular/core/testing';
import { PlatformLoginComponent } from './platform-login.component';
import { AuthService } from '../../../../core/auth/auth.service';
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
    loginPlatform: ReturnType<typeof vi.fn>;
  };

  beforeEach(async () => {
    mockAuthService = {
      loginPlatform: vi.fn(),
    };

    await TestBed.configureTestingModule({
      imports: [PlatformLoginComponent],
      providers: [
        provideRouter(routes),
        { provide: BASE_PATH, useValue: 'http://localhost:8080' },
        { provide: AuthService, useValue: mockAuthService },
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
    mockAuthService.loginPlatform.mockImplementation(() => {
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

    console.log('Current Router URL:', router.url);
    expect(router.url).toBe('/admin/apps');
  });
});
