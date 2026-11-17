import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { UserManagementService } from '../../core/api/api/user-management.service';
import { MeService } from '../../core/api/api/me.service';
import { PagedResponseUserListItem } from '../../core/api/model/paged-response-user-list-item';
import { UserDetailResponse } from '../../core/api/model/user-detail-response';
import { InviteUserRequest } from '../../core/api/model/invite-user-request';
import { UpdateUserRequest } from '../../core/api/model/update-user-request';
import { Pageable } from '../../core/api/model/pageable';
import type { MeResponse } from '../../core/api/model/me-response';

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

  resendInvitation(appId: string, tenantId: string, userId: string): Observable<void> {
    return this.userApi.resendInvitation(appId, tenantId, userId);
  }

  deleteUser(appId: string, tenantId: string, userId: string): Observable<void> {
    return this.userApi.deleteUser(appId, tenantId, userId);
  }
}
