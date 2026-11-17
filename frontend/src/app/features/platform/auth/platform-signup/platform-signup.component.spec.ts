import { ComponentFixture, TestBed } from '@angular/core/testing';
import { HttpErrorResponse } from '@angular/common/http';
import { PlatformSignupComponent } from './platform-signup.component';
import { PlatformAuthService } from '../../../../services/platform';
import { provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';
import { vi, describe, it, expect, beforeEach } from 'vitest';

describe('PlatformSignupComponent', () => {
  let fixture: ComponentFixture<PlatformSignupComponent>;
  let component: PlatformSignupComponent;
  let mockAuthService: {
    signup: ReturnType<typeof vi.fn>;
  };

  beforeEach(async () => {
    mockAuthService = {
      signup: vi.fn(),
    };

    await TestBed.configureTestingModule({
      imports: [PlatformSignupComponent],
      providers: [provideRouter([]), { provide: PlatformAuthService, useValue: mockAuthService }],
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
    mockAuthService.signup.mockReturnValue(of(void 0));

    component.signupForm.setValue({
      firstName: 'John',
      lastName: 'Doe',
      email: 'john.doe@example.com',
      password: 'StrongPassword123!',
      appName: 'Demo App',
      appSlug: 'demo-app',
    });

    component.onSubmit();

    expect(mockAuthService.signup).toHaveBeenCalledWith({
      firstName: 'John',
      lastName: 'Doe',
      email: 'john.doe@example.com',
      password: 'StrongPassword123!',
      appName: 'Demo App',
      appSlug: 'demo-app',
    });
    expect(component.submitted()).toBe(true);
    expect(component.submittedEmail()).toBe('john.doe@example.com');
  });

  it('should show error message if signup fails', () => {
    mockAuthService.signup.mockReturnValue(
      throwError(
        () =>
          new HttpErrorResponse({
            status: 400,
            error: { code: 'slug_taken' },
          }),
      ),
    );

    component.signupForm.setValue({
      firstName: 'John',
      lastName: 'Doe',
      email: 'john.doe@example.com',
      password: 'StrongPassword123!',
      appName: 'Demo App',
      appSlug: 'demo-app',
    });

    component.onSubmit();

    expect(component.submitted()).toBe(false);
    expect(component.errorMessage()).toBe('This slug is already taken. Please choose another one.');
  });

  it('rejects a 129 character password', () => {
    const longPassword = 'A'.repeat(129);
    component.signupForm.setValue({
      firstName: 'John',
      lastName: 'Doe',
      email: 'john.doe@example.com',
      password: longPassword,
      appName: 'Demo App',
      appSlug: 'demo-app',
    });

    expect(component.signupForm.get('password')?.hasError('maxlength')).toBe(true);
    expect(component.signupForm.valid).toBe(false);
  });
});
