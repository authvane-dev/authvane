import { Routes } from '@angular/router';
import { tenantManagerGuard } from '../core/guards/tenant-manager.guard';
import { TenantLayoutComponent } from '../features/tenant/tenant-layout/tenant-layout.component';
import { TenantOverviewComponent } from '../features/tenant/tenant-overview/tenant-overview.component';
import { UsersListComponent } from '../features/tenant/users/users-list/users-list.component';
import { RolesListComponent } from '../features/tenant/roles/roles-list/roles-list.component';
import { TenantSettingsComponent } from '../features/tenant/settings/tenant-settings.component';

export const TENANT_ROUTES: Routes = [
  {
    path: '',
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
];
