import { Routes } from '@angular/router';

export const routes: Routes = [
  {
    path: 'auth',
    loadChildren: () => import('./features/auth/auth.routes').then((m) => m.AUTH_ROUTES)
  },
  {
    path: 'platform',
    loadChildren: () => import('./features/platform/platform.routes').then((m) => m.PLATFORM_ROUTES)
  },
  {
    path: 'admin',
    loadChildren: () => import('./features/admin/admin.routes').then((m) => m.ADMIN_ROUTES)
  },
  {
    path: ':appSlug',
    loadChildren: () => import('./features/property/property.routes').then((m) => m.PROPERTY_ROUTES)
  },
  {
    path: '',
    redirectTo: 'admin/apps',
    pathMatch: 'full'
  },
  {
    path: '**',
    redirectTo: 'admin/apps'
  }
];
