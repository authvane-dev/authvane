import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { MeService, RoleManagementService, TenantManagementService } from '../../core/api/api/api';
import {
  MeResponse,
  RoleResponse,
  TenantResponse,
  UpdateTenantSettingsRequest,
} from '../../core/api/model/models';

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
