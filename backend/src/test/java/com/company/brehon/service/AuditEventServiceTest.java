package com.company.brehon.service;

import static org.junit.jupiter.api.Assertions.*;

import com.company.brehon.model.AuditEvent;
import com.company.brehon.model.AuditEventType;
import com.company.brehon.repository.AuditEventRepository;
import com.company.brehon.support.IntegrationTest;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@IntegrationTest
class AuditEventServiceTest {

    @Autowired private AuditEventService auditEventService;

    @Autowired private AuditEventRepository auditEventRepository;

    @BeforeEach
    void setUp() {
        auditEventRepository.deleteAll();
    }

    @Test
    @DisplayName("Should record audit event with current actor and details")
    void testRecordAuditEvent() {
        UUID appId = UUID.randomUUID();
        UUID tenantId = UUID.randomUUID();
        UUID targetId = UUID.randomUUID();

        AuditEvent event =
                auditEventService.record(
                        appId,
                        tenantId,
                        AuditEventType.LOGIN_SUCCEEDED,
                        "USER",
                        targetId,
                        Map.of("ip", "127.0.0.1", "browser", "Chrome"));

        assertNotNull(event.getId());
        assertEquals("SYSTEM", event.getActor());
        assertEquals(AuditEventType.LOGIN_SUCCEEDED.name(), event.getEventType());
        assertEquals(appId, event.getAppId());
        assertEquals(tenantId, event.getTenantId());
        assertEquals("127.0.0.1", event.getDetails().get("ip"));

        List<AuditEvent> saved = auditEventRepository.findByAppIdOrderByCreatedAtDesc(appId);
        assertEquals(1, saved.size());
    }

    @Test
    @DisplayName("recordInNewTransaction should persist audit event")
    void testRecordInNewTransaction() {
        UUID appId = UUID.randomUUID();
        UUID targetId = UUID.randomUUID();

        AuditEvent event =
                auditEventService.recordInNewTransaction(
                        appId,
                        null,
                        AuditEventType.LOGIN_FAILED,
                        "APP_MANAGER",
                        targetId,
                        Map.of("reason", "bad_password"));

        assertNotNull(event.getId());
        List<AuditEvent> saved = auditEventRepository.findByAppIdOrderByCreatedAtDesc(appId);
        assertEquals(1, saved.size());
        assertEquals("bad_password", saved.get(0).getDetails().get("reason"));
    }
}
