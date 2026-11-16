import { Routes } from '@angular/router';
import { authGuard } from '../../core/guards/auth.guard';

export const PROPERTY_ROUTES: Routes = [
  {
    path: 'login',
    loadComponent: () =>
      import('../auth/app/login/tenant-login.component').then((m) => m.TenantLoginComponent)
  },
  {
    path: 'reset-password',
    loadComponent: () =>
      import('../auth/app/reset-password.component').then((m) => m.AppResetPasswordComponent)
  },
  {
    path: 'accept-invitation',
    loadComponent: () =>
      import('../auth/app/accept-invitation.component').then((m) => m.AppAcceptInvitationComponent)
  },
  {
    path: 'verify-email',
    loadComponent: () =>
      import('../auth/app/verify-email.component').then((m) => m.AppVerifyEmailComponent)
  },
  {
    path: 'tenant',
    loadChildren: () =>
      import('../tenant/tenant.routes').then((m) => m.TENANT_ROUTES)
  },
  {
    path: '',
    canActivate: [authGuard],
    children: []
  }
];
