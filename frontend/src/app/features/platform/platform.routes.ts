import { Routes } from '@angular/router';
import { AuthLayoutComponent } from '../../shared/layout/auth-layout.component';

export const PLATFORM_ROUTES: Routes = [
  {
    path: '',
    component: AuthLayoutComponent,
    children: [
      {
        path: 'login',
        loadComponent: () =>
          import('../auth/platform/login.component').then((m) => m.PlatformLoginComponent)
      },
      {
        path: 'signup',
        loadComponent: () =>
          import('../auth/platform/signup.component').then((m) => m.PlatformSignupComponent)
      },
      {
        path: 'verify-email',
        loadComponent: () =>
          import('../auth/platform/verify-email.component').then((m) => m.PlatformVerifyEmailComponent)
      },
      {
        path: 'forgot-password',
        loadComponent: () =>
          import('../auth/platform/forgot-password.component').then((m) => m.PlatformForgotPasswordComponent)
      },
      {
        path: 'reset-password',
        loadComponent: () =>
          import('../auth/platform/reset-password.component').then((m) => m.PlatformResetPasswordComponent)
      },
      {
        path: 'accept-invitation',
        loadComponent: () =>
          import('../auth/platform/accept-invitation.component').then((m) => m.PlatformAcceptInvitationComponent)
      },
      {
        path: '',
        redirectTo: 'login',
        pathMatch: 'full'
      }
    ]
  }
];
