package com.company.uaa.service.impl;

import com.company.uaa.config.UaaProperties;
import com.company.uaa.model.SigningKey;
import com.company.uaa.model.SigningKeyStatus;
import com.company.uaa.repository.SigningKeyRepository;
import com.company.uaa.service.AfterCommit;
import com.company.uaa.service.ScheduledJob;
import com.company.uaa.service.ScheduledJobLockService;
import com.company.uaa.service.SigningKeyRetirementService;
import com.company.uaa.service.SigningKeyService;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class SigningKeyRetirementServiceImpl implements SigningKeyRetirementService {

    private static final Duration CLOCK_SKEW = Duration.ofMinutes(5);

    private final SigningKeyRepository signingKeyRepository;
    private final SigningKeyService signingKeyService;
    private final UaaProperties uaaProperties;
    private final Clock clock;
    private final ScheduledJobLockService scheduledJobLock;

    @Scheduled(cron = "${uaa.signing-key.retirement-cron:0 */15 * * * *}")
    @Transactional
    public void run() {
        if (!scheduledJobLock.tryAcquireForCurrentTransaction(
                ScheduledJob.SIGNING_KEY_RETIREMENT)) {
            log.info("Skipping signing key retirement; another instance holds the lock");
            return;
        }
        retireEligibleKeys();
    }

    @Transactional
    public int retireEligibleKeys() {
        Instant now = clock.instant();
        Duration accessTokenTtl = uaaProperties.getTokens().getAccessTokenTtl();
        Duration gracePeriod =
                accessTokenTtl.plus(SigningKeyServiceImpl.ACTIVE_KEY_CACHE_TTL).plus(CLOCK_SKEW);

        List<SigningKey> retiringKeys =
                signingKeyRepository.findByStatus(SigningKeyStatus.RETIRING);
        int retiredCount = 0;

        for (SigningKey retiringKey : retiringKeys) {
            UUID appId = retiringKey.getApp() != null ? retiringKey.getApp().getId() : null;

            Optional<SigningKey> activeReplacement =
                    appId != null
                            ? signingKeyRepository.findByAppIdAndStatus(
                                    appId, SigningKeyStatus.ACTIVE)
                            : signingKeyRepository.findByAppIdIsNullAndStatus(
                                    SigningKeyStatus.ACTIVE);

            if (activeReplacement.isPresent()) {
                Instant replacementActivatedAt = activeReplacement.get().getActivatedAt();
                Instant retirementCutoff = replacementActivatedAt.plus(gracePeriod);

                if (now.isAfter(retirementCutoff)) {
                    retiringKey.setStatus(SigningKeyStatus.RETIRED);
                    retiringKey.setRetiredAt(now);
                    signingKeyRepository.save(retiringKey);
                    retiredCount++;
                    UUID appIdOrNull =
                            retiringKey.getApp() != null ? retiringKey.getApp().getId() : null;
                    AfterCommit.run(() -> signingKeyService.evictCaches(appIdOrNull));
                    log.info(
                            "Retired signing key kid={} for scope {}",
                            retiringKey.getKid(),
                            appId != null ? appId : "PLATFORM");
                }
            }
        }

        return retiredCount;
    }
}
