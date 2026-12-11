import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { MeService, UserManagementService } from '../../core/api/api/api';
import {
  InviteUserRequest,
  MeResponse,
  Pageable,
  PagedResponseUserListItem,
  UpdateUserRequest,
  UserDetailResponse,
} from '../../core/api/model/models';

@Injectable({
  providedIn: 'root',
})
export class TenantUserService {
  private userApi = inject(UserManagementService);
  private meApi = inject(MeService);

  getMe(): Observable<MeResponse> {
    return this.meApi.me();
  }

  listUsers(
    appId: string,
    tenantId: string,
    pageable: Pageable,
    query?: string,
  ): Observable<PagedResponseUserListItem> {
    return this.userApi.listUsers(appId, tenantId, pageable, query);
  }

  getUser(appId: string, tenantId: string, userId: string): Observable<UserDetailResponse> {
    return this.userApi.getUser(appId, tenantId, userId);
  }

  inviteUser(
    appId: string,
    tenantId: string,
    request: InviteUserRequest,
  ): Observable<UserDetailResponse> {
    return this.userApi.inviteUser(appId, tenantId, request);
  }

  updateUser(
    appId: string,
    tenantId: string,
    userId: string,
    request: UpdateUserRequest,
  ): Observable<UserDetailResponse> {
    return this.userApi.updateUser(appId, tenantId, userId, request);
  }

  assignRole(appId: string, tenantId: string, userId: string, roleId: string): Observable<void> {
    return this.userApi.assignRole(appId, tenantId, userId, roleId);
  }

  revokeRole(appId: string, tenantId: string, userId: string, roleId: string): Observable<void> {
    return this.userApi.revokeRole(appId, tenantId, userId, roleId);
  }

  disableUser(appId: string, tenantId: string, userId: string): Observable<void> {
    return this.userApi.disableUser(appId, tenantId, userId);
  }

  enableUser(appId: string, tenantId: string, userId: string): Observable<void> {
    return this.userApi.enableUser(appId, tenantId, userId);
  }

  unlockUser(appId: string, tenantId: string, userId: string): Observable<void> {
    return this.userApi.unlockUser(appId, tenantId, userId);
  }

  resetUserMfa(appId: string, tenantId: string, userId: string): Observable<void> {
    return this.userApi.resetUserMfa(appId, tenantId, userId);
  }

  resendInvitation(appId: string, tenantId: string, userId: string): Observable<void> {
    return this.userApi.resendInvitation(appId, tenantId, userId);
  }

  deleteUser(appId: string, tenantId: string, userId: string): Observable<void> {
    return this.userApi.deleteUser(appId, tenantId, userId);
  }
}
