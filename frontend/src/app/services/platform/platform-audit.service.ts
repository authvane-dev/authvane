import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { AuditEventsManagementService } from '../../core/api/api/api';
import { Pageable, PagedResponseAuditEventResponse } from '../../core/api/model/models';

@Injectable({
  providedIn: 'root',
})
export class PlatformAuditService {
  private auditApi = inject(AuditEventsManagementService);

  listAuditEvents(
    appId: string,
    pageable: Pageable,
    tenantId?: string,
    eventType?: string,
    actor?: string,
    from?: string,
    to?: string,
  ): Observable<PagedResponseAuditEventResponse> {
    return this.auditApi.listAuditEvents(appId, pageable, tenantId, eventType, actor, from, to);
  }
}
