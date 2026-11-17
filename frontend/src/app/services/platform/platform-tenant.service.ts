import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { TenantManagementService } from '../../core/api/api/tenant-management.service';
import { TenantManagerManagementService } from '../../core/api/api/tenant-manager-management.service';
import { RoleManagementService } from '../../core/api/api/role-management.service';
import { PagedResponseTenantSummaryResponse } from '../../core/api/model/paged-response-tenant-summary-response';
import { TenantResponse } from '../../core/api/model/tenant-response';
import { CreateTenantRequest } from '../../core/api/model/create-tenant-request';
import { UpdateTenantRequest } from '../../core/api/model/update-tenant-request';
import { Pageable } from '../../core/api/model/pageable';
import { TenantManagerResponse } from '../../core/api/model/tenant-manager-response';
import { InviteTenantManagerRequest } from '../../core/api/model/invite-tenant-manager-request';
import { RoleResponse } from '../../core/api/model/role-response';

@Injectable({
  providedIn: 'root',
})
export class PlatformTenantService {
  private tenantApi = inject(TenantManagementService);
  private tenantManagerApi = inject(TenantManagerManagementService);
  private roleApi = inject(RoleManagementService);

  // Tenant CRUD
  listTenants(
    appId: string,
    pageable: Pageable,
    query?: string,
  ): Observable<PagedResponseTenantSummaryResponse> {
    return this.tenantApi.listTenants(appId, pageable, query);
  }

  getTenant(appId: string, tenantId: string): Observable<TenantResponse> {
    return this.tenantApi.getTenant(appId, tenantId);
  }

  createTenant(appId: string, request: CreateTenantRequest): Observable<TenantResponse> {
    return this.tenantApi.createTenant(appId, request);
  }

  updateTenant(
    appId: string,
    tenantId: string,
    request: UpdateTenantRequest,
  ): Observable<TenantResponse> {
    return this.tenantApi.updateTenant(appId, tenantId, request);
  }

  enableTenant(appId: string, tenantId: string): Observable<TenantResponse> {
    return this.tenantApi.enableTenant(appId, tenantId);
  }

  disableTenant(appId: string, tenantId: string): Observable<TenantResponse> {
    return this.tenantApi.disableTenant(appId, tenantId);
  }

  deleteTenant(appId: string, tenantId: string): Observable<void> {
    return this.tenantApi.deleteTenant(appId, tenantId);
  }

  // Tenant Managers
  listTenantManagers(appId: string, tenantId: string): Observable<TenantManagerResponse[]> {
    return this.tenantManagerApi.listTenantManagers(appId, tenantId);
  }

  assignOrInviteTenantManager(
    appId: string,
    tenantId: string,
    request: InviteTenantManagerRequest,
  ): Observable<TenantManagerResponse> {
    return this.tenantManagerApi.assignOrInviteTenantManager(appId, tenantId, request);
  }

  revokeTenantManager(appId: string, tenantId: string, userId: string): Observable<void> {
    return this.tenantManagerApi.revokeTenantManager(appId, tenantId, userId);
  }

  // Roles in tenant context for platform view
  listRoles(appId: string, tenantId: string): Observable<RoleResponse[]> {
    return this.roleApi.listRoles(appId, tenantId);
  }
}
