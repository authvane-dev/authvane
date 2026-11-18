import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import {
  PermissionCatalogManagementService,
  RoleTemplatesManagementService,
} from '../../core/api/api/api';
import {
  CreateRoleTemplateRequest,
  PermissionResponse,
  RoleTemplateResponse,
  SetPermissionsRequest,
  UpdateRoleTemplateRequest,
} from '../../core/api/model/models';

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
