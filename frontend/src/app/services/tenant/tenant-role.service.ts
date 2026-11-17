import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { RoleManagementService } from '../../core/api/api/role-management.service';
import { PermissionCatalogManagementService } from '../../core/api/api/permission-catalog-management.service';
import { MeService } from '../../core/api/api/me.service';
import { RoleResponse } from '../../core/api/model/role-response';
import { CreateRoleRequest } from '../../core/api/model/create-role-request';
import { UpdateRoleRequest } from '../../core/api/model/update-role-request';
import { PermissionResponse } from '../../core/api/model/permission-response';
import type { MeResponse } from '../../core/api/model/me-response';

@Injectable({
  providedIn: 'root',
})
export class TenantRoleService {
  private roleApi = inject(RoleManagementService);
  private permissionApi = inject(PermissionCatalogManagementService);
  private meApi = inject(MeService);

  getMe(): Observable<MeResponse> {
    return this.meApi.me();
  }

  listRoles(appId: string, tenantId: string): Observable<RoleResponse[]> {
    return this.roleApi.listRoles(appId, tenantId);
  }

  getRole(appId: string, tenantId: string, roleId: string): Observable<RoleResponse> {
    return this.roleApi.getRole(appId, tenantId, roleId);
  }

  createRole(
    appId: string,
    tenantId: string,
    request: CreateRoleRequest,
  ): Observable<RoleResponse> {
    return this.roleApi.createRole(appId, tenantId, request);
  }

  updateRole(
    appId: string,
    tenantId: string,
    roleId: string,
    request: UpdateRoleRequest,
  ): Observable<RoleResponse> {
    return this.roleApi.updateRole(appId, tenantId, roleId, request);
  }

  deleteRole(appId: string, tenantId: string, roleId: string): Observable<void> {
    return this.roleApi.deleteRole(appId, tenantId, roleId);
  }

  assignPermission(
    appId: string,
    tenantId: string,
    roleId: string,
    permissionId: string,
  ): Observable<RoleResponse> {
    return this.roleApi.assignPermission(appId, tenantId, roleId, permissionId);
  }

  revokePermission(
    appId: string,
    tenantId: string,
    roleId: string,
    permissionId: string,
  ): Observable<void> {
    return this.roleApi.revokePermission(appId, tenantId, roleId, permissionId);
  }

  listAppPermissions(appId: string): Observable<PermissionResponse[]> {
    return this.permissionApi.listPermissions(appId);
  }
}
