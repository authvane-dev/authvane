import { Routes } from '@angular/router';

export const routes: Routes = [
  // Platform routes (Auth flows at /platform/*, e.g. /platform/login)
  {
    path: 'platform',
    loadChildren: () => import('./route/platform.routes').then((m) => m.PLATFORM_ROUTES),
  },

  // Admin console routes (apps list, app details, tenants)
  {
    path: 'admin',
    loadChildren: () => import('./route/platform.routes').then((m) => m.PLATFORM_ADMIN_ROUTES),
  },

  // Tenant routes (:appSlug/login, :appSlug/tenant/*)
  {
    path: ':appSlug',
    loadChildren: () => import('./route/tenant.routes').then((m) => m.TENANT_ROUTES),
  },

  // Default redirects
  {
    path: '',
    redirectTo: 'admin/apps',
    pathMatch: 'full',
  },
  {
    path: '**',
    redirectTo: 'admin/apps',
  },
];
