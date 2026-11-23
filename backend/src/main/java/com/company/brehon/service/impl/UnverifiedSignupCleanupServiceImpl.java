package com.company.brehon.service.impl;

import com.company.brehon.model.App;
import com.company.brehon.model.AppManager;
import com.company.brehon.model.AppManagerStatus;
import com.company.brehon.model.AppMembership;
import com.company.brehon.repository.*;
import com.company.brehon.service.PiiMasking;
import com.company.brehon.service.ScheduledJob;
import com.company.brehon.service.ScheduledJobLockService;
import com.company.brehon.service.UnverifiedSignupCleanupService;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class UnverifiedSignupCleanupServiceImpl implements UnverifiedSignupCleanupService {

    private static final Duration EXPIRATION_THRESHOLD = Duration.ofDays(7);

    private final AppManagerRepository appManagerRepository;
    private final AppMembershipRepository appMembershipRepository;
    private final AppRepository appRepository;
    private final ClientRepository clientRepository;
    private final SigningKeyRepository signingKeyRepository;
    private final VerificationTokenRepository verificationTokenRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final Clock clock;
    private final ScheduledJobLockService scheduledJobLock;

    @Scheduled(cron = "${brehon.cleanup.unverified-signups-cron:0 0 2 * * *}") // Every night at 02:00
    @Transactional
    public void run() {
        if (!scheduledJobLock.tryAcquireForCurrentTransaction(
                ScheduledJob.UNVERIFIED_SIGNUP_CLEANUP)) {
            log.info("Skipping unverified signup cleanup; another instance holds the lock");
            return;
        }
        cleanUnverifiedSignups();
    }

    @Transactional
    public int cleanUnverifiedSignups() {
        Instant threshold = clock.instant().minus(EXPIRATION_THRESHOLD);
        List<AppManager> staleManagers =
                appManagerRepository.findByStatusAndCreatedAtBefore(
                        AppManagerStatus.PENDING_VERIFICATION, threshold);

        int count = 0;
        for (AppManager manager : staleManagers) {
            cleanSingleManager(manager);
            count++;
        }

        if (count > 0) {
            log.info("Cleaned up {} unverified signups older than {}", count, threshold);
        }
        return count;
    }

    private void cleanSingleManager(AppManager manager) {
        // Find all memberships of this manager
        List<AppMembership> memberships =
                appMembershipRepository.findByAppManagerId(manager.getId());

        for (AppMembership membership : memberships) {
            UUID appId = membership.getApp().getId();
            App app = appRepository.findById(appId).orElse(null);
            if (app != null) {
                List<AppMembership> appMemberships = appMembershipRepository.findByAppId(appId);

                // If this manager is the sole member/owner of the app, delete the app and its
                // resources
                if (appMemberships.size() <= 1) {
                    clientRepository.deleteAll(clientRepository.findByAppId(appId));
                    signingKeyRepository.deleteAll(signingKeyRepository.findByAppId(appId));
                    appMembershipRepository.deleteAll(appMemberships);
                    appRepository.delete(app);
                    log.info(
                            "Deleted abandoned app slug={} for unverified manager id={}",
                            app.getSlug(),
                            manager.getId());
                } else {
                    appMembershipRepository.delete(membership);
                }
            }
        }

        // Delete verification tokens and refresh tokens
        verificationTokenRepository.deleteAll(
                verificationTokenRepository.findByAppManagerId(manager.getId()));
        refreshTokenRepository.deleteAll(
                refreshTokenRepository.findAll().stream()
                        .filter(
                                rt ->
                                        rt.getAppManager() != null
                                                && rt.getAppManager()
                                                        .getId()
                                                        .equals(manager.getId()))
                        .toList());

        appManagerRepository.delete(manager);
        log.info(
                "Deleted unverified manager id={}, email={}",
                manager.getId(),
                PiiMasking.maskEmail(manager.getEmail()));
    }
}
