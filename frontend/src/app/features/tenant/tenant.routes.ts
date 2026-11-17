import { Routes } from '@angular/router';
import { tenantManagerGuard } from '../../core/guards/tenant-manager.guard';
import { TenantLayoutComponent } from './tenant-layout.component';
import { TenantOverviewComponent } from './tenant-overview.component';
import { UsersListComponent } from './users/users-list.component';
import { RolesListComponent } from './roles/roles-list.component';
import { TenantSettingsComponent } from './settings/tenant-settings.component';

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
      },
      {
        path: 'users',
        component: UsersListComponent
      },
      {
        path: 'roles',
        component: RolesListComponent
      },
      {
        path: 'settings',
        component: TenantSettingsComponent
      }
    ]
  }
];
