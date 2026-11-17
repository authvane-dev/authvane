import { Routes } from '@angular/router';
import { tenantManagerGuard } from '../core/guards/tenant-manager.guard';
import { AuthLayoutComponent } from '../shared/layout/auth-layout/auth-layout.component';
import { TenantLayoutComponent } from '../features/tenant/tenant-layout/tenant-layout.component';
import { TenantOverviewComponent } from '../features/tenant/tenant-overview/tenant-overview.component';
import { TenantUsersListComponent } from '../features/tenant/users/tenant-users-list/tenant-users-list.component';
import { TenantRolesListComponent } from '../features/tenant/roles/tenant-roles-list/tenant-roles-list.component';
import { TenantSettingsComponent } from '../features/tenant/tenant-settings/tenant-settings.component';

export const TENANT_ROUTES: Routes = [
  {
    path: '',
    redirectTo: 'login',
    pathMatch: 'full',
  },
  // Tenant authentication flows (login, password reset, invitations) under AuthLayoutComponent
  {
    path: '',
    component: AuthLayoutComponent,
    children: [
      {
        path: 'login',
        loadComponent: () =>
          import('../features/tenant/auth/tenant-login/tenant-login.component').then(
            (m) => m.TenantLoginComponent,
          ),
      },
      {
        path: 'forgot-password',
        loadComponent: () =>
          import('../features/tenant/auth/tenant-forgot-password/tenant-forgot-password.component').then(
            (m) => m.TenantForgotPasswordComponent,
          ),
      },
      {
        path: 'reset-password',
        loadComponent: () =>
          import('../features/tenant/auth/tenant-reset-password/tenant-reset-password.component').then(
            (m) => m.TenantResetPasswordComponent,
          ),
      },
      {
        path: 'accept-invitation',
        loadComponent: () =>
          import('../features/tenant/auth/tenant-accept-invitation/tenant-accept-invitation.component').then(
            (m) => m.TenantAcceptInvitationComponent,
          ),
      },
      {
        path: 'verify-email',
        loadComponent: () =>
          import('../features/tenant/auth/tenant-verify-email/tenant-verify-email.component').then(
            (m) => m.TenantVerifyEmailComponent,
          ),
      },
    ],
  },

  // Tenant management portal (requires tenantManagerGuard)
  {
    path: 'tenant',
    component: TenantLayoutComponent,
    canActivate: [tenantManagerGuard],
    children: [
      {
        path: '',
        redirectTo: 'overview',
        pathMatch: 'full',
      },
      {
        path: 'overview',
        component: TenantOverviewComponent,
      },
      {
        path: 'users',
        component: TenantUsersListComponent,
      },
      {
        path: 'roles',
        component: TenantRolesListComponent,
      },
      {
        path: 'settings',
        component: TenantSettingsComponent,
      },
    ],
  },
];
