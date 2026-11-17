import { Routes } from '@angular/router';
import { AuthLayoutComponent } from '../shared/layout/auth-layout/auth-layout.component';

export const PLATFORM_ROUTES: Routes = [
  {
    path: '',
    component: AuthLayoutComponent,
    children: [
      {
        path: 'login',
        loadComponent: () =>
          import('../features/auth/platform/login/login.component').then(
            (m) => m.PlatformLoginComponent,
          ),
      },
      {
        path: 'signup',
        loadComponent: () =>
          import('../features/auth/platform/signup/signup.component').then(
            (m) => m.PlatformSignupComponent,
          ),
      },
      {
        path: 'verify-email',
        loadComponent: () =>
          import('../features/auth/platform/verify-email/verify-email.component').then(
            (m) => m.PlatformVerifyEmailComponent,
          ),
      },
      {
        path: 'forgot-password',
        loadComponent: () =>
          import('../features/auth/platform/forgot-password/forgot-password.component').then(
            (m) => m.PlatformForgotPasswordComponent,
          ),
      },
      {
        path: 'reset-password',
        loadComponent: () =>
          import('../features/auth/platform/reset-password/reset-password.component').then(
            (m) => m.PlatformResetPasswordComponent,
          ),
      },
      {
        path: 'accept-invitation',
        loadComponent: () =>
          import('../features/auth/platform/accept-invitation/accept-invitation.component').then(
            (m) => m.PlatformAcceptInvitationComponent,
          ),
      },
      {
        path: '',
        redirectTo: 'login',
        pathMatch: 'full',
      },
    ],
  },
];
