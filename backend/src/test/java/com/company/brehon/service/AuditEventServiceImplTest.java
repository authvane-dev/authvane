package com.company.brehon.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.company.brehon.model.AuditEvent;
import com.company.brehon.model.AuditEventType;
import com.company.brehon.repository.AuditEventRepository;
import com.company.brehon.service.impl.AuditEventServiceImpl;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AuditEventServiceImplTest {

    @Mock private AuditEventRepository auditEventRepository;

    @Mock private ActorContextService actorContextService;

    private SimpleMeterRegistry meterRegistry;
    private AuditEventServiceImpl auditEventService;

    @BeforeEach
    void setUp() {
        meterRegistry = new SimpleMeterRegistry();
        auditEventService =
                new AuditEventServiceImpl(auditEventRepository, actorContextService, meterRegistry);
        when(auditEventRepository.save(any(AuditEvent.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    @DisplayName("Should increment brehon.audit.events counter with platform scope when appId is null")
    void testRecordAuditEventWithNullAppId() {
        when(actorContextService.getCurrentActor()).thenReturn("SYSTEM");

        auditEventService.record(
                null,
                null,
                AuditEventType.LOGIN_FAILED,
                "USER",
                UUID.randomUUID(),
                Map.of("reason", "bad_password"));

        double count =
                meterRegistry
                        .get("brehon.audit.events")
                        .tag("type", AuditEventType.LOGIN_FAILED.name())
                        .tag("scope", "platform")
                        .counter()
                        .count();
        assertEquals(1.0, count);
    }

    @Test
    @DisplayName("Should increment brehon.audit.events counter with app scope when appId is present")
    void testRecordAuditEventWithAppId() {
        when(actorContextService.getCurrentActor()).thenReturn("USER");
        UUID appId = UUID.randomUUID();

        auditEventService.record(
                appId,
                UUID.randomUUID(),
                AuditEventType.LOGIN_SUCCEEDED,
                "USER",
                UUID.randomUUID(),
                Map.of("ip", "127.0.0.1"));

        double count =
                meterRegistry
                        .get("brehon.audit.events")
                        .tag("type", AuditEventType.LOGIN_SUCCEEDED.name())
                        .tag("scope", "app")
                        .counter()
                        .count();
        assertEquals(1.0, count);
    }
}
