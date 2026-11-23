package com.company.brehon.controller;

import com.company.brehon.dto.AuditEventResponse;
import com.company.brehon.dto.PagedResponse;
import com.company.brehon.service.AppAccessGuardService;
import com.company.brehon.service.AuditEventQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/apps/{appId}/audit-events")
@RequiredArgsConstructor
@Tag(
        name = "Audit Events Management",
        description = "Query security audit event logs for an application")
@SecurityRequirement(name = "bearerAuth")
public class AuditEventController {

    private static final Set<String> ALLOWED_SORT_PROPERTIES = Set.of("createdAt");

    private final AuditEventQueryService auditEventQueryService;
    private final AppAccessGuardService appAccessGuard;

    @Access(AccessRule.APP_MEMBER)
    @GetMapping
    @Operation(
            summary = "List and filter security audit event logs for an application",
            operationId = "listAuditEvents")
    public ResponseEntity<PagedResponse<AuditEventResponse>> listAuditEvents(
            @PathVariable UUID appId,
            @RequestParam(required = false) UUID tenantId,
            @RequestParam(required = false) String eventType,
            @RequestParam(required = false) String actor,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
                    Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
                    Instant to,
            @PageableDefault(size = 50) Pageable pageable) {

        UUID managerId = appAccessGuard.getCurrentAppManagerPrincipal().appManagerId();
        Pageable validatedPageable = PageRequests.allowedSort(pageable, ALLOWED_SORT_PROPERTIES);

        return ResponseEntity.ok(
                auditEventQueryService.queryAuditEvents(
                        appId, managerId, tenantId, eventType, actor, from, to, validatedPageable));
    }
}
