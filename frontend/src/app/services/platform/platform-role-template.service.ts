import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { RoleTemplatesManagementService } from '../../core/api/api/role-templates-management.service';
import { PermissionCatalogManagementService } from '../../core/api/api/permission-catalog-management.service';
import { RoleTemplateResponse } from '../../core/api/model/role-template-response';
import { CreateRoleTemplateRequest } from '../../core/api/model/create-role-template-request';
import { UpdateRoleTemplateRequest } from '../../core/api/model/update-role-template-request';
import { SetPermissionsRequest } from '../../core/api/model/set-permissions-request';
import { PermissionResponse } from '../../core/api/model/permission-response';

@Injectable({
  providedIn: 'root',
})
export class PlatformRoleTemplateService {
  private roleTemplateApi = inject(RoleTemplatesManagementService);
  private permissionApi = inject(PermissionCatalogManagementService);

  listRoleTemplates(appId: string): Observable<RoleTemplateResponse[]> {
    return this.roleTemplateApi.listRoleTemplates(appId);
  }

  getRoleTemplate(appId: string, templateId: string): Observable<RoleTemplateResponse> {
    return this.roleTemplateApi.getRoleTemplate(appId, templateId);
  }

  createRoleTemplate(
    appId: string,
    request: CreateRoleTemplateRequest,
  ): Observable<RoleTemplateResponse> {
    return this.roleTemplateApi.createRoleTemplate(appId, request);
  }

  updateRoleTemplate(
    appId: string,
    templateId: string,
    request: UpdateRoleTemplateRequest,
  ): Observable<RoleTemplateResponse> {
    return this.roleTemplateApi.updateRoleTemplate(appId, templateId, request);
  }

  setPermissions(
    appId: string,
    templateId: string,
    request: SetPermissionsRequest,
  ): Observable<RoleTemplateResponse> {
    return this.roleTemplateApi.setPermissions(appId, templateId, request);
  }

  deleteRoleTemplate(appId: string, templateId: string): Observable<void> {
    return this.roleTemplateApi.deleteRoleTemplate(appId, templateId);
  }

  listPermissions(appId: string): Observable<PermissionResponse[]> {
    return this.permissionApi.listPermissions(appId);
  }
}
