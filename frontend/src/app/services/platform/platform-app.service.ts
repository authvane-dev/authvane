import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { AppManagementService } from '../../core/api/api/app-management.service';
import { SigningKeysManagementService } from '../../core/api/api/signing-keys-management.service';
import { AppManagerManagementService } from '../../core/api/api/app-manager-management.service';
import { ClientManagementService } from '../../core/api/api/client-management.service';
import { PermissionCatalogManagementService } from '../../core/api/api/permission-catalog-management.service';
import { AppSummaryResponse } from '../../core/api/model/app-summary-response';
import { AppResponse } from '../../core/api/model/app-response';
import { CreateAppRequest } from '../../core/api/model/create-app-request';
import { UpdateAppRequest } from '../../core/api/model/update-app-request';
import { SigningKeyResponse } from '../../core/api/model/signing-key-response';
import { ManagerResponse } from '../../core/api/model/manager-response';
import { InviteManagerRequest } from '../../core/api/model/invite-manager-request';
import { ClientResponse } from '../../core/api/model/client-response';
import { CreateClientRequest } from '../../core/api/model/create-client-request';
import { UpdateClientRequest } from '../../core/api/model/update-client-request';
import { ClientSecretResponse } from '../../core/api/model/client-secret-response';
import { PermissionResponse } from '../../core/api/model/permission-response';
import { CreatePermissionRequest } from '../../core/api/model/create-permission-request';
import { UpdatePermissionRequest } from '../../core/api/model/update-permission-request';

@Injectable({
  providedIn: 'root',
})
export class PlatformAppService {
  private appApi = inject(AppManagementService);
  private signingKeysApi = inject(SigningKeysManagementService);
  private appManagerApi = inject(AppManagerManagementService);
  private clientApi = inject(ClientManagementService);
  private permissionApi = inject(PermissionCatalogManagementService);

  // App CRUD
  listApps(): Observable<AppSummaryResponse[]> {
    return this.appApi.listApps();
  }

  getApp(appId: string): Observable<AppResponse> {
    return this.appApi.getApp(appId);
  }

  createApp(request: CreateAppRequest): Observable<AppResponse> {
    return this.appApi.createApp(request);
  }

  updateApp(appId: string, request: UpdateAppRequest): Observable<AppResponse> {
    return this.appApi.updateApp(appId, request);
  }

  enableApp(appId: string): Observable<AppResponse> {
    return this.appApi.enableApp(appId);
  }

  disableApp(appId: string): Observable<AppResponse> {
    return this.appApi.disableApp(appId);
  }

  // Signing Keys
  listSigningKeys(appId: string): Observable<SigningKeyResponse[]> {
    return this.signingKeysApi.listKeys(appId);
  }

  rotateSigningKey(appId: string): Observable<SigningKeyResponse> {
    return this.signingKeysApi.rotateKey(appId);
  }

  // App Managers
  listManagers(appId: string): Observable<ManagerResponse[]> {
    return this.appManagerApi.listManagers(appId);
  }

  inviteManager(appId: string, request: InviteManagerRequest): Observable<ManagerResponse> {
    return this.appManagerApi.inviteManager(appId, request);
  }

  removeManager(appId: string, appManagerId: string): Observable<void> {
    return this.appManagerApi.removeManager(appId, appManagerId);
  }

  transferOwnership(appId: string, appManagerId: string): Observable<void> {
    return this.appManagerApi.transferOwnership(appId, appManagerId);
  }

  // Clients
  listClients(appId: string): Observable<ClientResponse[]> {
    return this.clientApi.listClients(appId);
  }

  createClient(appId: string, request: CreateClientRequest): Observable<ClientSecretResponse> {
    return this.clientApi.createClient(appId, request);
  }

  updateClient(
    appId: string,
    clientId: string,
    request: UpdateClientRequest,
  ): Observable<ClientResponse> {
    return this.clientApi.updateClient(appId, clientId, request);
  }

  rotateClientSecret(appId: string, clientId: string): Observable<ClientSecretResponse> {
    return this.clientApi.rotateSecret(appId, clientId);
  }

  enableClient(appId: string, clientId: string): Observable<ClientResponse> {
    return this.clientApi.enableClient(appId, clientId);
  }

  disableClient(appId: string, clientId: string): Observable<ClientResponse> {
    return this.clientApi.disableClient(appId, clientId);
  }

  deleteClient(appId: string, clientId: string): Observable<void> {
    return this.clientApi.deleteClient(appId, clientId);
  }

  // Permissions Catalog
  listPermissions(appId: string): Observable<PermissionResponse[]> {
    return this.permissionApi.listPermissions(appId);
  }

  createPermission(
    appId: string,
    request: CreatePermissionRequest,
  ): Observable<PermissionResponse> {
    return this.permissionApi.createPermission(appId, request);
  }

  updatePermission(
    appId: string,
    permissionId: string,
    request: UpdatePermissionRequest,
  ): Observable<PermissionResponse> {
    return this.permissionApi.updatePermission(appId, permissionId, request);
  }

  deletePermission(appId: string, permissionId: string): Observable<void> {
    return this.permissionApi.deletePermission(appId, permissionId);
  }
}
