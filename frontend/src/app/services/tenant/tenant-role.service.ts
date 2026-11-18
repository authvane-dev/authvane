import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import {
  MeService,
  PermissionCatalogManagementService,
  RoleManagementService,
} from '../../core/api/api/api';
import {
  CreateRoleRequest,
  MeResponse,
  PermissionResponse,
  RoleResponse,
  UpdateRoleRequest,
} from '../../core/api/model/models';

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
