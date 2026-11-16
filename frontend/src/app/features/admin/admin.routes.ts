import { Routes } from '@angular/router';
import { authenticatedGuard } from '../../core/guards/authenticated.guard';
import { AdminLayoutComponent } from '../../shared/layout/admin-layout.component';

export const ADMIN_ROUTES: Routes = [
  {
    path: '',
    component: AdminLayoutComponent,
    canActivate: [authenticatedGuard],
    children: [
      {
        path: 'apps',
        loadComponent: () =>
          import('./apps/app-list.component').then((m) => m.AppListComponent)
      },
      {
        path: 'apps/:appId',
        loadComponent: () =>
          import('./apps/app-detail.component').then((m) => m.AppDetailComponent)
      },
      {
        path: 'apps/:appId/tenants/:tenantId',
        loadComponent: () =>
          import('./apps/tenants/tenant-detail.component').then((m) => m.TenantDetailComponent)
      },
      {
        path: '',
        redirectTo: 'apps',
        pathMatch: 'full'
      }
    ]
  }
];
