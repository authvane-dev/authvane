import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import {
  RoleManagementService,
  TenantManagementService,
  TenantManagerManagementService,
} from '../../core/api/api/api';
import {
  CreateTenantRequest,
  InviteTenantManagerRequest,
  Pageable,
  PagedResponseTenantManagerResponse,
  PagedResponseTenantSummaryResponse,
  RoleResponse,
  TenantManagerResponse,
  TenantResponse,
  UpdateTenantRequest,
} from '../../core/api/model/models';
import { fetchAllPages } from '../fetch-all-pages';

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
  listTenantManagers(
    appId: string,
    tenantId: string,
    pageable: Pageable,
  ): Observable<PagedResponseTenantManagerResponse> {
    return this.tenantManagerApi.listTenantManagers(appId, tenantId, pageable);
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

  // Roles in tenant context for platform view (using fetchAllPages)
  listAllRoles(appId: string, tenantId: string): Observable<RoleResponse[]> {
    return fetchAllPages((page, size) => this.roleApi.listRoles(appId, tenantId, { page, size }));
  }
}
