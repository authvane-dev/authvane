import { Routes } from '@angular/router';
import { tenantManagerGuard } from '../../core/guards/tenant-manager.guard';
import { TenantLayoutComponent } from './tenant-layout.component';
import { TenantOverviewComponent } from './tenant-overview.component';

export const TENANT_ROUTES: Routes = [
  {
    path: '',
    component: TenantLayoutComponent,
    canActivate: [tenantManagerGuard],
    children: [
      {
        path: '',
        redirectTo: 'overview',
        pathMatch: 'full'
      },
      {
        path: 'overview',
        component: TenantOverviewComponent
      }
    ]
  }
];
