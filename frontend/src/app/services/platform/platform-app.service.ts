import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import {
  AppManagementService,
  AppManagerManagementService,
  ClientManagementService,
  IdentityProviderManagementService,
  PermissionCatalogManagementService,
  SigningKeysManagementService,
} from '../../core/api/api/api';
import {
  AppResponse,
  AppTurnstileRequest,
  ClientCreatedResponse,
  ClientResponse,
  ClientSecretResponse,
  CreateAppRequest,
  CreateClientRequest,
  CreateIdentityProviderRequest,
  CreatePermissionRequest,
  IdentityProviderDiscoveryRequest,
  IdentityProviderDiscoveryResponse,
  IdentityProviderResponse,
  InviteManagerRequest,
  ManagerResponse,
  Pageable,
  PagedResponseAppSummaryResponse,
  PagedResponseClientResponse,
  PagedResponseIdentityProviderResponse,
  PagedResponseManagerResponse,
  PagedResponsePermissionResponse,
  PagedResponseSigningKeyResponse,
  PermissionResponse,
  SigningKeyResponse,
  UpdateAppRequest,
  UpdateClientRequest,
  UpdateIdentityProviderRequest,
  UpdatePermissionRequest,
} from '../../core/api/model/models';

@Injectable({
  providedIn: 'root',
})
export class PlatformAppService {
  private appApi = inject(AppManagementService);
  private signingKeysApi = inject(SigningKeysManagementService);
  private appManagerApi = inject(AppManagerManagementService);
  private clientApi = inject(ClientManagementService);
  private identityProviderApi = inject(IdentityProviderManagementService);
  private permissionApi = inject(PermissionCatalogManagementService);

  // App CRUD
  listApps(pageable: Pageable): Observable<PagedResponseAppSummaryResponse> {
    return this.appApi.listApps(pageable);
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

  enableApp(appId: string): Observable<void> {
    return this.appApi.enableApp(appId);
  }

  disableApp(appId: string): Observable<void> {
    return this.appApi.disableApp(appId);
  }

  configureTurnstile(appId: string, request: AppTurnstileRequest): Observable<void> {
    return this.appApi.configureTurnstile(appId, request);
  }

  removeTurnstile(appId: string): Observable<void> {
    return this.appApi.removeTurnstile(appId);
  }

  // Signing Keys
  listSigningKeys(appId: string, pageable: Pageable): Observable<PagedResponseSigningKeyResponse> {
    return this.signingKeysApi.listKeys(appId, pageable);
  }

  rotateSigningKey(appId: string): Observable<SigningKeyResponse> {
    return this.signingKeysApi.rotateKey(appId);
  }

  // App Managers
  listManagers(appId: string, pageable: Pageable): Observable<PagedResponseManagerResponse> {
    return this.appManagerApi.listManagers(appId, pageable);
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
  listClients(appId: string, pageable: Pageable): Observable<PagedResponseClientResponse> {
    return this.clientApi.listClients(appId, pageable);
  }

  createClient(appId: string, request: CreateClientRequest): Observable<ClientCreatedResponse> {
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

  // Identity Providers
  listIdentityProviders(
    appId: string,
    pageable: Pageable,
  ): Observable<PagedResponseIdentityProviderResponse> {
    return this.identityProviderApi.listIdentityProviders(appId, pageable);
  }

  createIdentityProvider(
    appId: string,
    request: CreateIdentityProviderRequest,
  ): Observable<IdentityProviderResponse> {
    return this.identityProviderApi.createIdentityProvider(appId, request);
  }

  updateIdentityProvider(
    appId: string,
    providerId: string,
    request: UpdateIdentityProviderRequest,
  ): Observable<IdentityProviderResponse> {
    return this.identityProviderApi.updateIdentityProvider(appId, providerId, request);
  }

  deleteIdentityProvider(appId: string, providerId: string): Observable<void> {
    return this.identityProviderApi.deleteIdentityProvider(appId, providerId);
  }

  discoverIdentityProvider(
    appId: string,
    request: IdentityProviderDiscoveryRequest,
  ): Observable<IdentityProviderDiscoveryResponse> {
    return this.identityProviderApi.discoverIdentityProvider(appId, request);
  }

  // Permissions Catalog
  listPermissions(
    appId: string,
    pageable: Pageable,
    group?: string,
    status?: 'ACTIVE' | 'DEPRECATED',
    source?: 'CODE' | 'MANUAL',
  ): Observable<PagedResponsePermissionResponse> {
    return this.permissionApi.listPermissions(appId, pageable, group, status, source);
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
