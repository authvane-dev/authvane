import { Routes } from '@angular/router';
import { authGuard } from '../core/guards/auth.guard';

export const PROPERTY_ROUTES: Routes = [
  {
    path: 'login',
    loadComponent: () =>
      import('../features/auth/app/login/tenant-login.component').then(
        (m) => m.TenantLoginComponent,
      ),
  },
  {
    path: 'reset-password',
    loadComponent: () =>
      import('../features/auth/app/reset-password/reset-password.component').then(
        (m) => m.AppResetPasswordComponent,
      ),
  },
  {
    path: 'accept-invitation',
    loadComponent: () =>
      import('../features/auth/app/accept-invitation/accept-invitation.component').then(
        (m) => m.AppAcceptInvitationComponent,
      ),
  },
  {
    path: 'verify-email',
    loadComponent: () =>
      import('../features/auth/app/verify-email/verify-email.component').then(
        (m) => m.AppVerifyEmailComponent,
      ),
  },
  {
    path: 'tenant',
    loadChildren: () => import('./tenant.routes').then((m) => m.TENANT_ROUTES),
  },
  {
    path: '',
    canActivate: [authGuard],
    children: [],
  },
];
