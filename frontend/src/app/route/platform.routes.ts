import { Routes } from '@angular/router';
import { authenticatedGuard } from '../core/guards/authenticated.guard';
import { AdminLayoutComponent } from '../shared/layout/admin-layout/admin-layout.component';
import { AuthLayoutComponent } from '../shared/layout/auth-layout/auth-layout.component';

/**
 * Platform Authentication Routes (/platform/*)
 */
export const PLATFORM_ROUTES: Routes = [
  {
    path: '',
    component: AuthLayoutComponent,
    children: [
      {
        path: 'login',
        loadComponent: () =>
          import('../features/platform/auth/login/login.component').then(
            (m) => m.PlatformLoginComponent,
          ),
      },
      {
        path: 'signup',
        loadComponent: () =>
          import('../features/platform/auth/signup/signup.component').then(
            (m) => m.PlatformSignupComponent,
          ),
      },
      {
        path: 'verify-email',
        loadComponent: () =>
          import(
            '../features/platform/auth/verify-email/verify-email.component'
          ).then((m) => m.PlatformVerifyEmailComponent),
      },
      {
        path: 'forgot-password',
        loadComponent: () =>
          import(
            '../features/platform/auth/forgot-password/forgot-password.component'
          ).then((m) => m.PlatformForgotPasswordComponent),
      },
      {
        path: 'reset-password',
        loadComponent: () =>
          import(
            '../features/platform/auth/reset-password/reset-password.component'
          ).then((m) => m.PlatformResetPasswordComponent),
      },
      {
        path: 'accept-invitation',
        loadComponent: () =>
          import(
            '../features/platform/auth/accept-invitation/accept-invitation.component'
          ).then((m) => m.PlatformAcceptInvitationComponent),
      },
      {
        path: '',
        redirectTo: 'login',
        pathMatch: 'full',
      },
    ],
  },
];

/**
 * Platform Admin Console Routes (/admin/*)
 */
export const PLATFORM_ADMIN_ROUTES: Routes = [
  {
    path: '',
    component: AdminLayoutComponent,
    canActivate: [authenticatedGuard],
    children: [
      {
        path: 'apps',
        loadComponent: () =>
          import('../features/platform/admin/apps/app-list/app-list.component').then(
            (m) => m.AppListComponent,
          ),
      },
      {
        path: 'apps/:appId',
        loadComponent: () =>
          import(
            '../features/platform/admin/apps/app-detail/app-detail.component'
          ).then((m) => m.AppDetailComponent),
      },
      {
        path: 'apps/:appId/tenants/:tenantId',
        loadComponent: () =>
          import(
            '../features/platform/admin/apps/tenants/tenant-detail/tenant-detail.component'
          ).then((m) => m.TenantDetailComponent),
      },
      {
        path: '',
        redirectTo: 'apps',
        pathMatch: 'full',
      },
    ],
  },
];
