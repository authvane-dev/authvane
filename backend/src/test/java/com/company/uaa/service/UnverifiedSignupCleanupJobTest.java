package com.company.uaa.service.cleanup;

import static org.junit.jupiter.api.Assertions.*;

import com.company.uaa.model.entity.*;
import com.company.uaa.model.enums.*;
import com.company.uaa.repository.*;
import com.company.uaa.service.app.AppProvisioningService;
import com.company.uaa.support.IntegrationTest;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

@IntegrationTest
class UnverifiedSignupCleanupJobTest {

    @Autowired private AppManagerRepository appManagerRepository;

    @Autowired private AppRepository appRepository;

    @Autowired private AppMembershipRepository appMembershipRepository;

    @Autowired private ClientRepository clientRepository;

    @Autowired private SigningKeyRepository signingKeyRepository;

    @Autowired private VerificationTokenRepository verificationTokenRepository;

    @Autowired private RefreshTokenRepository refreshTokenRepository;

    @Autowired private AppProvisioningService appProvisioningService;

    @Autowired private UnverifiedSignupCleanupService cleanupJob;

    @Autowired private JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName(
            "Stale unverified signup (>7 days) and its app are cleaned up; fresh and verified signups remain")
    void testCleanupStaleUnverifiedSignups() {
        Instant now = Instant.now();

        // 1. Stale unverified manager (created 8 days ago)
        AppManager staleManager =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("stale-" + UUID.randomUUID() + "@example.com")
                                .firstName("Stale")
                                .lastName("Manager")
                                .passwordHash("hash")
                                .status(AppManagerStatus.PENDING_VERIFICATION)
                                .build());

        String staleSlug = "stale-app-" + UUID.randomUUID().toString().substring(0, 8);
        App staleApp =
                appProvisioningService.createApp(staleManager.getId(), "Stale App", staleSlug);

        // Manually adjust createdAt to 8 days ago in DB
        jdbcTemplate.update(
                "UPDATE app_managers SET created_at = ? WHERE id = ?",
                Timestamp.from(now.minus(8, ChronoUnit.DAYS)),
                staleManager.getId());

        // 2. Fresh unverified manager (created 5 days ago)
        AppManager freshManager =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("fresh-" + UUID.randomUUID() + "@example.com")
                                .firstName("Fresh")
                                .lastName("Manager")
                                .passwordHash("hash")
                                .status(AppManagerStatus.PENDING_VERIFICATION)
                                .build());

        String freshSlug = "fresh-app-" + UUID.randomUUID().toString().substring(0, 8);
        App freshApp =
                appProvisioningService.createApp(freshManager.getId(), "Fresh App", freshSlug);

        jdbcTemplate.update(
                "UPDATE app_managers SET created_at = ? WHERE id = ?",
                Timestamp.from(now.minus(5, ChronoUnit.DAYS)),
                freshManager.getId());

        // 3. Verified manager (created 10 days ago)
        AppManager verifiedManager =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("verified-" + UUID.randomUUID() + "@example.com")
                                .firstName("Verified")
                                .lastName("Manager")
                                .passwordHash("hash")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        String verifiedSlug = "verified-app-" + UUID.randomUUID().toString().substring(0, 8);
        App verifiedApp =
                appProvisioningService.createApp(
                        verifiedManager.getId(), "Verified App", verifiedSlug);

        jdbcTemplate.update(
                "UPDATE app_managers SET created_at = ? WHERE id = ?",
                Timestamp.from(now.minus(10, ChronoUnit.DAYS)),
                verifiedManager.getId());

        // Execute cleanup job
        int cleaned = cleanupJob.cleanUnverifiedSignups();
        assertTrue(cleaned >= 1);

        // Stale manager and its app must be deleted
        assertTrue(appManagerRepository.findById(staleManager.getId()).isEmpty());
        assertTrue(appRepository.findById(staleApp.getId()).isEmpty());

        // Stale slug can now be reused!
        assertDoesNotThrow(
                () ->
                        appProvisioningService.createApp(
                                verifiedManager.getId(), "Reused App", staleSlug));

        // Fresh and verified managers must remain
        assertTrue(appManagerRepository.findById(freshManager.getId()).isPresent());
        assertTrue(appRepository.findById(freshApp.getId()).isPresent());

        assertTrue(appManagerRepository.findById(verifiedManager.getId()).isPresent());
        assertTrue(appRepository.findById(verifiedApp.getId()).isPresent());
    }
}
