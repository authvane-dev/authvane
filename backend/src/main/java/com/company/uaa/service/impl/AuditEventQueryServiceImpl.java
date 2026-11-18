package com.company.uaa.service.audit.impl;

import com.company.uaa.dto.audit.AuditEventResponse;
import com.company.uaa.dto.common.PagedResponse;
import com.company.uaa.mapper.AuditEventMapper;
import com.company.uaa.model.entity.AuditEvent;
import com.company.uaa.repository.AuditEventRepository;
import com.company.uaa.service.access.AppAccessGuardService;
import com.company.uaa.service.audit.AuditEventQueryService;
import jakarta.persistence.criteria.Predicate;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AuditEventQueryServiceImpl implements AuditEventQueryService {

    private final AuditEventRepository auditEventRepository;
    private final AuditEventMapper auditEventMapper;
    private final AppAccessGuardService appAccessGuard;

    @Transactional(readOnly = true)
    public PagedResponse<AuditEventResponse> queryAuditEvents(
            UUID appId,
            UUID managerId,
            UUID tenantId,
            String eventType,
            String actor,
            Instant from,
            Instant to,
            Pageable pageable) {

        appAccessGuard.requireMember(appId, managerId);

        Specification<AuditEvent> spec =
                (root, query, cb) -> {
                    List<Predicate> predicates = new ArrayList<>();
                    predicates.add(cb.equal(root.get("appId"), appId));

                    if (tenantId != null) {
                        predicates.add(cb.equal(root.get("tenantId"), tenantId));
                    }
                    if (eventType != null && !eventType.isBlank()) {
                        predicates.add(cb.equal(root.get("eventType"), eventType.trim()));
                    }
                    if (actor != null && !actor.isBlank()) {
                        predicates.add(
                                cb.like(
                                        cb.lower(root.get("actor")),
                                        "%" + actor.trim().toLowerCase() + "%"));
                    }
                    if (from != null) {
                        predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), from));
                    }
                    if (to != null) {
                        predicates.add(cb.lessThanOrEqualTo(root.get("createdAt"), to));
                    }

                    return cb.and(predicates.toArray(new Predicate[0]));
                };

        Pageable sortedPageable =
                pageable.getSort().isSorted()
                        ? pageable
                        : PageRequest.of(
                                pageable.getPageNumber(),
                                pageable.getPageSize(),
                                Sort.by(Sort.Direction.DESC, "createdAt"));

        Page<AuditEvent> page = auditEventRepository.findAll(spec, sortedPageable);
        List<AuditEventResponse> responses =
                page.getContent().stream().map(auditEventMapper::toResponse).toList();

        return PagedResponse.of(page, responses);
    }
}
