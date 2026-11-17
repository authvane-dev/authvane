import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { TenantManagementService } from '../../core/api/api/tenant-management.service';
import { MeService } from '../../core/api/api/me.service';
import { RoleManagementService } from '../../core/api/api/role-management.service';
import { TenantResponse } from '../../core/api/model/tenant-response';
import { UpdateTenantSettingsRequest } from '../../core/api/model/update-tenant-settings-request';
import { MeResponse } from '../../core/api/model/me-response';
import { RoleResponse } from '../../core/api/model/role-response';

@Injectable({
  providedIn: 'root',
})
export class TenantSettingsService {
  private tenantApi = inject(TenantManagementService);
  private meApi = inject(MeService);
  private roleApi = inject(RoleManagementService);

  getTenant(appId: string, tenantId: string): Observable<TenantResponse> {
    return this.tenantApi.getTenant(appId, tenantId);
  }

  updateSettings(
    appId: string,
    tenantId: string,
    request: UpdateTenantSettingsRequest,
  ): Observable<TenantResponse> {
    return this.tenantApi.updateTenantSettings(appId, tenantId, request);
  }

  getMe(): Observable<MeResponse> {
    return this.meApi.me();
  }

  listRoles(appId: string, tenantId: string): Observable<RoleResponse[]> {
    return this.roleApi.listRoles(appId, tenantId);
  }
}
