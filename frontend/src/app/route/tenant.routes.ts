import { Routes } from '@angular/router';
import { authGuard } from '../core/guards/auth.guard';
import { tenantManagerGuard } from '../core/guards/tenant-manager.guard';
import { TenantLayoutComponent } from '../features/tenant/tenant-layout/tenant-layout.component';
import { TenantOverviewComponent } from '../features/tenant/tenant-overview/tenant-overview.component';
import { UsersListComponent } from '../features/tenant/users/users-list/users-list.component';
import { RolesListComponent } from '../features/tenant/roles/roles-list/roles-list.component';
import { TenantSettingsComponent } from '../features/tenant/settings/tenant-settings.component';

export const TENANT_ROUTES: Routes = [
  // Tenant authentication flows (login, password reset, invitations)
  {
    path: 'login',
    loadComponent: () =>
      import('../features/auth/tenant/login/tenant-login.component').then(
        (m) => m.TenantLoginComponent,
      ),
  },
  {
    path: 'reset-password',
    loadComponent: () =>
      import('../features/auth/tenant/reset-password/reset-password.component').then(
        (m) => m.AppResetPasswordComponent,
      ),
  },
  {
    path: 'accept-invitation',
    loadComponent: () =>
      import('../features/auth/tenant/accept-invitation/accept-invitation.component').then(
        (m) => m.AppAcceptInvitationComponent,
      ),
  },
  {
    path: 'verify-email',
    loadComponent: () =>
      import('../features/auth/tenant/verify-email/verify-email.component').then(
        (m) => m.AppVerifyEmailComponent,
      ),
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
        component: UsersListComponent,
      },
      {
        path: 'roles',
        component: RolesListComponent,
      },
      {
        path: 'settings',
        component: TenantSettingsComponent,
      },
    ],
  },

  {
    path: '',
    canActivate: [authGuard],
    children: [],
  },
];
