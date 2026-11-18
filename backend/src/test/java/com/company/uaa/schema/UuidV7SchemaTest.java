package com.company.uaa.schema;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.*;

import com.company.uaa.model.entity.AppManager;
import com.company.uaa.model.entity.AuditEvent;
import com.company.uaa.model.entity.RefreshToken;
import com.company.uaa.model.enums.AppManagerStatus;
import com.company.uaa.model.enums.AuditEventType;
import com.company.uaa.repository.AppManagerRepository;
import com.company.uaa.repository.AuditEventRepository;
import com.company.uaa.repository.RefreshTokenRepository;
import com.company.uaa.service.token.RefreshTokenService;
import com.company.uaa.service.token.SessionSubject;
import com.company.uaa.support.IntegrationTest;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.Id;
import jakarta.persistence.metamodel.EntityType;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.hibernate.annotations.UuidGenerator;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

@IntegrationTest
class UuidV7SchemaTest {

    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private EntityManagerFactory entityManagerFactory;
    @Autowired private AppManagerRepository appManagerRepository;
    @Autowired private AuditEventRepository auditEventRepository;
    @Autowired private RefreshTokenRepository refreshTokenRepository;
    @Autowired private RefreshTokenService refreshTokenService;
    @Autowired private TransactionTemplate transactionTemplate;

    @Test
    @DisplayName("databaseFunctionGeneratesVersionSeven: version is 7, variant is 2")
    void databaseFunctionGeneratesVersionSeven() {
        UUID dbUuid = jdbcTemplate.queryForObject("SELECT uuid_generate_v7()", UUID.class);
        assertNotNull(dbUuid);
        assertEquals(7, dbUuid.version());
        assertEquals(2, dbUuid.variant());
    }

    @Test
    @DisplayName("databaseFunctionIsTimeOrdered: consecutive calls with pg_sleep are time-ordered")
    void databaseFunctionIsTimeOrdered() {
        UUID u1 = jdbcTemplate.queryForObject("SELECT uuid_generate_v7()", UUID.class);
        jdbcTemplate.execute("SELECT pg_sleep(0.002)");
        UUID u2 = jdbcTemplate.queryForObject("SELECT uuid_generate_v7()", UUID.class);

        assertNotNull(u1);
        assertNotNull(u2);
        long msb1 = u1.getMostSignificantBits();
        long msb2 = u2.getMostSignificantBits();

        int cmp = Long.compareUnsigned(msb1 >>> 16, msb2 >>> 16);
        assertTrue(cmp <= 0, "Second UUID timestamp bits should be >= first UUID timestamp bits");
    }

    @Test
    @DisplayName(
            "everyUuidPrimaryKeyDefaultsToVersionSeven: table id defaults in public schema use uuid_generate_v7()")
    void everyUuidPrimaryKeyDefaultsToVersionSeven() {
        List<Map<String, Object>> columns =
                jdbcTemplate.queryForList(
                        "SELECT table_name, column_name, column_default "
                                + "FROM information_schema.columns "
                                + "WHERE table_schema = 'public' "
                                + "  AND column_name = 'id' "
                                + "  AND data_type = 'uuid'");

        assertThat(columns).isNotEmpty();

        for (Map<String, Object> col : columns) {
            String tableName = (String) col.get("table_name");
            String colDefault = (String) col.get("column_default");
            assertNotNull(
                    colDefault, "Table " + tableName + ".id primary key must have a default value");
            assertTrue(
                    colDefault.contains("uuid_generate_v7()"),
                    "Table "
                            + tableName
                            + ".id default must contain uuid_generate_v7(), but was: "
                            + colDefault);
        }
    }

    @Test
    @DisplayName(
            "everyEntityWithUuidIdUsesVersionSevenGenerator: JPA entities with UUID @Id declare @UuidGenerator VERSION_7")
    void everyEntityWithUuidIdUsesVersionSevenGenerator() {
        List<String> missingOrWrong = new ArrayList<>();

        for (EntityType<?> entityType : entityManagerFactory.getMetamodel().getEntities()) {
            Class<?> javaType = entityType.getJavaType();
            for (Field field : javaType.getDeclaredFields()) {
                if (field.isAnnotationPresent(Id.class) && field.getType().equals(UUID.class)) {
                    UuidGenerator gen = field.getAnnotation(UuidGenerator.class);
                    if (gen == null || gen.style() != UuidGenerator.Style.VERSION_7) {
                        missingOrWrong.add(javaType.getSimpleName() + "#" + field.getName());
                    }
                }
            }
        }

        assertThat(missingOrWrong)
                .withFailMessage(
                        "Entities missing or not using VERSION_7 @UuidGenerator on UUID @Id: %s",
                        missingOrWrong)
                .isEmpty();
    }

    @Test
    @DisplayName(
            "persistedEntitiesGetVersionSevenIds: AppManager and AuditEvent get version 7 IDs on persist")
    void persistedEntitiesGetVersionSevenIds() {
        AppManager manager =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("v7-mgr-" + UUID.randomUUID() + "@example.com")
                                .passwordHash("hash")
                                .firstName("V7")
                                .lastName("Manager")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        AuditEvent event =
                auditEventRepository.save(
                        AuditEvent.builder()
                                .eventType(AuditEventType.LOGIN_SUCCEEDED.name())
                                .targetType("APP_MANAGER")
                                .targetId(manager.getId())
                                .actor("system")
                                .details(Map.of("test", true))
                                .build());

        assertNotNull(manager.getId());
        assertEquals(7, manager.getId().version(), "AppManager id should be UUIDv7");

        assertNotNull(event.getId());
        assertEquals(7, event.getId().version(), "AuditEvent id should be UUIDv7");
    }

    @Test
    @DisplayName("newSessionFamilyIdIsVersionSeven: startSession creates family_id with version 7")
    void newSessionFamilyIdIsVersionSeven() {
        AppManager manager =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("v7-session-" + UUID.randomUUID() + "@example.com")
                                .passwordHash("hash")
                                .firstName("Session")
                                .lastName("Manager")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        SessionSubject subject = new SessionSubject.AppManagerSession(manager.getId());
        refreshTokenService.startSession(subject);

        List<RefreshToken> tokens =
                refreshTokenRepository.findAll().stream()
                        .filter(
                                t ->
                                        t.getAppManager() != null
                                                && manager.getId()
                                                        .equals(t.getAppManager().getId()))
                        .toList();

        assertThat(tokens).isNotEmpty();
        RefreshToken token = tokens.get(0);
        assertNotNull(token.getFamilyId());
        assertEquals(7, token.getFamilyId().version(), "family_id should be UUIDv7");
    }
}
