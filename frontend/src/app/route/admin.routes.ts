import { Routes } from '@angular/router';
import { authenticatedGuard } from '../core/guards/authenticated.guard';
import { AdminLayoutComponent } from '../shared/layout/admin-layout/admin-layout.component';

export const ADMIN_ROUTES: Routes = [
  {
    path: '',
    component: AdminLayoutComponent,
    canActivate: [authenticatedGuard],
    children: [
      {
        path: 'apps',
        loadComponent: () =>
          import('../features/admin/apps/app-list/app-list.component').then(
            (m) => m.AppListComponent,
          ),
      },
      {
        path: 'apps/:appId',
        loadComponent: () =>
          import('../features/admin/apps/app-detail/app-detail.component').then(
            (m) => m.AppDetailComponent,
          ),
      },
      {
        path: 'apps/:appId/tenants/:tenantId',
        loadComponent: () =>
          import('../features/admin/apps/tenants/tenant-detail/tenant-detail.component').then(
            (m) => m.TenantDetailComponent,
          ),
      },
      {
        path: '',
        redirectTo: 'apps',
        pathMatch: 'full',
      },
    ],
  },
];
