import { Routes } from '@angular/router';
import { authenticatedGuard } from '../core/guards/authenticated.guard';
import { AdminLayoutComponent } from '../shared/layout/admin-layout/admin-layout.component';
import { AuthLayoutComponent } from '../shared/layout/auth-layout/auth-layout.component';
import { AppDetailStore } from '../features/platform/admin/apps/app-detail.store';
import { TenantDetailStore } from '../features/platform/admin/apps/tenants/tenant-detail.store';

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
        title: 'Sign in',
        loadComponent: () =>
          import('../features/platform/auth/platform-login/platform-login.component').then(
            (m) => m.PlatformLoginComponent,
          ),
      },
      {
        path: 'mfa-setup',
        title: 'Set up two-step verification',
        loadComponent: () =>
          import('../features/platform/auth/platform-mfa-setup/platform-mfa-setup.component').then(
            (m) => m.PlatformMfaSetupComponent,
          ),
      },
      {
        path: 'signup',
        title: 'Create account',
        loadComponent: () =>
          import('../features/platform/auth/platform-signup/platform-signup.component').then(
            (m) => m.PlatformSignupComponent,
          ),
      },
      {
        path: 'verify-email',
        title: 'Verify email',
        loadComponent: () =>
          import('../features/platform/auth/platform-verify-email/platform-verify-email.component').then(
            (m) => m.PlatformVerifyEmailComponent,
          ),
      },
      {
        path: 'forgot-password',
        title: 'Forgot password',
        loadComponent: () =>
          import('../features/platform/auth/platform-forgot-password/platform-forgot-password.component').then(
            (m) => m.PlatformForgotPasswordComponent,
          ),
      },
      {
        path: 'reset-password',
        title: 'Reset password',
        loadComponent: () =>
          import('../features/platform/auth/platform-reset-password/platform-reset-password.component').then(
            (m) => m.PlatformResetPasswordComponent,
          ),
      },
      {
        path: 'accept-invitation',
        title: 'Accept invitation',
        loadComponent: () =>
          import('../features/platform/auth/platform-accept-invitation/platform-accept-invitation.component').then(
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
        title: 'Applications',
        loadComponent: () =>
          import('../features/platform/admin/apps/platform-app-list/platform-app-list.component').then(
            (m) => m.PlatformAppListComponent,
          ),
      },
      {
        path: 'account/security',
        title: 'Account security',
        loadComponent: () =>
          import('../features/platform/admin/account/account-security.component').then(
            (m) => m.AccountSecurityComponent,
          ),
      },
      {
        path: 'apps/:appId/tenants/:tenantId',
        loadComponent: () =>
          import('../features/platform/admin/apps/tenants/platform-tenant-detail/platform-tenant-detail.component').then(
            (m) => m.PlatformTenantDetailComponent,
          ),
        providers: [TenantDetailStore],
        children: [
          { path: '', redirectTo: 'settings', pathMatch: 'full' },
          {
            path: 'settings',
            title: 'Tenant settings',
            loadComponent: () =>
              import('../features/platform/admin/apps/tenants/settings/platform-tenant-settings.component').then(
                (m) => m.PlatformTenantSettingsComponent,
              ),
          },
          {
            path: 'tenant-managers',
            title: 'Tenant managers',
            loadComponent: () =>
              import('../features/platform/admin/apps/tenants/tenant-managers/platform-tenant-managers.component').then(
                (m) => m.PlatformTenantManagersComponent,
              ),
          },
          {
            path: 'users',
            title: 'Users',
            loadComponent: () =>
              import('../features/tenant/users/tenant-users-list/tenant-users-list.component').then(
                (m) => m.TenantUsersListComponent,
              ),
          },
          {
            path: 'roles',
            title: 'Roles',
            loadComponent: () =>
              import('../features/tenant/roles/tenant-roles-list/tenant-roles-list.component').then(
                (m) => m.TenantRolesListComponent,
              ),
          },
        ],
      },
      {
        path: 'apps/:appId',
        loadComponent: () =>
          import('../features/platform/admin/apps/platform-app-detail/platform-app-detail.component').then(
            (m) => m.PlatformAppDetailComponent,
          ),
        providers: [AppDetailStore],
        children: [
          { path: '', redirectTo: 'managers', pathMatch: 'full' },
          {
            path: 'managers',
            title: 'Managers',
            loadComponent: () =>
              import('../features/platform/admin/apps/managers/platform-app-managers.component').then(
                (m) => m.PlatformAppManagersComponent,
              ),
          },
          {
            path: 'clients',
            title: 'Clients',
            loadComponent: () =>
              import('../features/platform/admin/apps/clients/platform-app-clients.component').then(
                (m) => m.PlatformAppClientsComponent,
              ),
          },
          {
            path: 'identity-providers',
            title: 'Identity providers',
            loadComponent: () =>
              import('../features/platform/admin/apps/identity-providers/platform-app-identity-providers.component').then(
                (m) => m.PlatformAppIdentityProvidersComponent,
              ),
          },
          {
            path: 'permissions',
            title: 'Permissions',
            loadComponent: () =>
              import('../features/platform/admin/apps/permissions/platform-app-permissions.component').then(
                (m) => m.PlatformAppPermissionsComponent,
              ),
          },
          {
            path: 'role-templates',
            title: 'Role templates',
            loadComponent: () =>
              import('../features/platform/admin/apps/platform-role-templates/platform-role-templates.component').then(
                (m) => m.PlatformRoleTemplatesComponent,
              ),
          },
          {
            path: 'tenants',
            title: 'Tenants',
            loadComponent: () =>
              import('../features/platform/admin/apps/tenants/platform-tenants/platform-tenants.component').then(
                (m) => m.PlatformTenantsComponent,
              ),
          },
          {
            path: 'signing-keys',
            title: 'Signing keys',
            loadComponent: () =>
              import('../features/platform/admin/apps/signing-keys/platform-app-signing-keys.component').then(
                (m) => m.PlatformAppSigningKeysComponent,
              ),
          },
          {
            path: 'audit-events',
            title: 'Audit events',
            loadComponent: () =>
              import('../features/platform/admin/apps/platform-audit-events-list/platform-audit-events-list.component').then(
                (m) => m.PlatformAuditEventsListComponent,
              ),
          },
          {
            path: 'settings',
            title: 'Settings',
            loadComponent: () =>
              import('../features/platform/admin/apps/settings/platform-app-settings.component').then(
                (m) => m.PlatformAppSettingsComponent,
              ),
          },
        ],
      },
      {
        path: '',
        redirectTo: 'apps',
        pathMatch: 'full',
      },
    ],
  },
];
