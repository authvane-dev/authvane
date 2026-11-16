import { ComponentFixture, TestBed } from '@angular/core/testing';
import { PlatformSignupComponent } from './signup.component';
import { AuthService } from '../../../core/auth/auth.service';
import { provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';
import { vi, describe, it, expect, beforeEach } from 'vitest';

describe('PlatformSignupComponent', () => {
  let fixture: ComponentFixture<PlatformSignupComponent>;
  let component: PlatformSignupComponent;
  let mockAuthService: {
    signupPlatform: ReturnType<typeof vi.fn>;
  };

  beforeEach(async () => {
    mockAuthService = {
      signupPlatform: vi.fn()
    };

    await TestBed.configureTestingModule({
      imports: [PlatformSignupComponent],
      providers: [
        provideRouter([]),
        { provide: AuthService, useValue: mockAuthService }
      ]
    }).compileComponents();

    fixture = TestBed.createComponent(PlatformSignupComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('should auto-derive slug from app name', () => {
    component.signupForm.patchValue({ appName: 'My Awesome Portal!' });
    component.onAppNameChange();

    expect(component.signupForm.get('appSlug')?.value).toBe('my-awesome-portal');
  });

  it('should not overwrite slug once user manually edits it', () => {
    component.signupForm.patchValue({ appName: 'First Name' });
    component.onAppNameChange();
    expect(component.signupForm.get('appSlug')?.value).toBe('first-name');

    // User manually modifies slug
    component.isSlugManuallyEdited = true;
    component.signupForm.patchValue({ appSlug: 'custom-slug', appName: 'Second Name' });
    component.onAppNameChange();

    expect(component.signupForm.get('appSlug')?.value).toBe('custom-slug');
  });

  it('should submit valid signup request and switch to submitted view', () => {
    mockAuthService.signupPlatform.mockReturnValue(of(void 0));

    component.signupForm.setValue({
      firstName: 'John',
      lastName: 'Doe',
      email: 'john.doe@example.com',
      password: 'StrongPassword123!',
      appName: 'Demo App',
      appSlug: 'demo-app'
    });

    component.onSubmit();

    expect(mockAuthService.signupPlatform).toHaveBeenCalledWith({
      firstName: 'John',
      lastName: 'Doe',
      email: 'john.doe@example.com',
      password: 'StrongPassword123!',
      appName: 'Demo App',
      appSlug: 'demo-app'
    });
    expect(component.submitted()).toBe(true);
    expect(component.submittedEmail()).toBe('john.doe@example.com');
  });

  it('should show error message if signup fails', () => {
    mockAuthService.signupPlatform.mockReturnValue(
      throwError(() => ({ error: { detail: 'Slug is already taken' } }))
    );

    component.signupForm.setValue({
      firstName: 'John',
      lastName: 'Doe',
      email: 'john.doe@example.com',
      password: 'StrongPassword123!',
      appName: 'Demo App',
      appSlug: 'demo-app'
    });

    component.onSubmit();

    expect(component.submitted()).toBe(false);
    expect(component.errorMessage()).toBe('Slug is already taken');
  });
});
