import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { AuditEventsManagementService } from '../../core/api/api/audit-events-management.service';
import { PagedResponseAuditEventResponse } from '../../core/api/model/paged-response-audit-event-response';
import { Pageable } from '../../core/api/model/pageable';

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
