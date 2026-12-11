package com.authvane.core.service.impl;

import com.authvane.core.config.AuthvaneProperties;
import com.authvane.core.controller.ApiException;
import com.authvane.core.controller.ErrorCode;
import com.authvane.core.model.AppManager;
import com.authvane.core.model.AuditEventType;
import com.authvane.core.model.MfaFactor;
import com.authvane.core.model.MfaFactorStatus;
import com.authvane.core.model.MfaFactorType;
import com.authvane.core.model.MfaPolicy;
import com.authvane.core.model.MfaRecoveryCode;
import com.authvane.core.model.User;
import com.authvane.core.repository.AppManagerRepository;
import com.authvane.core.repository.MfaFactorRepository;
import com.authvane.core.repository.MfaRecoveryCodeRepository;
import com.authvane.core.repository.UserRepository;
import com.authvane.core.service.AuditEventService;
import com.authvane.core.service.KeyEncryptionService;
import com.authvane.core.service.MfaFactorService;
import com.authvane.core.service.MfaOwner;
import com.authvane.core.service.RecoveryCodeGenerator;
import com.authvane.core.service.TotpParameters;
import com.authvane.core.service.TotpService;
import com.authvane.core.service.support.Base32;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class MfaFactorServiceImpl implements MfaFactorService {

    private final MfaFactorRepository mfaFactorRepository;
    private final MfaRecoveryCodeRepository mfaRecoveryCodeRepository;
    private final AppManagerRepository appManagerRepository;
    private final UserRepository userRepository;
    private final TotpService totpService;
    private final RecoveryCodeGenerator recoveryCodeGenerator;
    private final KeyEncryptionService keyEncryptionService;
    private final AuditEventService auditEventService;
    private final AuthvaneProperties properties;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public MfaStatus status(MfaOwner owner, MfaPolicy policy) {
        Optional<MfaFactor> active = findActiveFactor(owner);
        if (active.isEmpty()) {
            return new MfaStatus(false, null, 0, policy);
        }
        long remaining =
                mfaRecoveryCodeRepository.countByFactorIdAndUsedAtIsNull(active.get().getId());
        return new MfaStatus(true, active.get().getType().name(), (int) remaining, policy);
    }

    @Override
    @Transactional
    public MfaSetupResult startSetup(MfaOwner owner, MfaPolicy policy) {
        if (policy == MfaPolicy.OFF) {
            throw new ApiException(
                    ErrorCode.MFA_DISABLED, "Multi-factor authentication is disabled");
        }
        if (hasActiveFactor(owner)) {
            throw new ApiException(
                    ErrorCode.MFA_ALREADY_ENABLED,
                    "Multi-factor authentication is already enabled");
        }

        deletePendingFactor(owner);
        mfaFactorRepository.flush();

        AuthvaneProperties.Totp totpConfig = properties.getMfa().getTotp();
        TotpParameters params =
                new TotpParameters(
                        totpConfig.getAlgorithm(), totpConfig.getDigits(), totpConfig.getPeriod());
        byte[] secretBytes = totpService.generateSecret(params);
        String base32Secret = Base32.encode(secretBytes);
        String encryptedSecret = keyEncryptionService.encrypt(secretBytes, associatedData(owner));

        MfaFactor.MfaFactorBuilder builder =
                MfaFactor.builder()
                        .type(MfaFactorType.TOTP)
                        .status(MfaFactorStatus.PENDING)
                        .secretEncrypted(encryptedSecret)
                        .algorithm(params.algorithm())
                        .digits((short) params.digits())
                        .periodSeconds((short) params.period().toSeconds())
                        .createdAt(clock.instant());

        String issuer;
        String accountName;
        if (owner instanceof MfaOwner.AppManagerOwner(UUID appManagerId)) {
            AppManager manager =
                    appManagerRepository
                            .findById(appManagerId)
                            .orElseThrow(
                                    () ->
                                            new ApiException(
                                                    ErrorCode.NOT_FOUND, "App Manager not found"));
            builder.appManager(manager);
            issuer = properties.getMfa().getPlatformIssuer();
            accountName = manager.getEmail();
        } else {
            MfaOwner.UserOwner userOwner = (MfaOwner.UserOwner) owner;
            User user =
                    userRepository
                            .findById(userOwner.userId())
                            .orElseThrow(
                                    () -> new ApiException(ErrorCode.NOT_FOUND, "User not found"));
            builder.user(user);
            issuer = user.getApp().getName();
            accountName = user.getEmail();
        }

        mfaFactorRepository.saveAndFlush(builder.build());

        String uri = totpService.otpauthUri(issuer, accountName, base32Secret, params);
        return new MfaSetupResult(
                base32Secret,
                uri,
                params.algorithm(),
                params.digits(),
                (int) params.period().toSeconds());
    }

    @Override
    @Transactional
    public List<String> confirm(MfaOwner owner, String code) {
        if (hasActiveFactor(owner)) {
            throw new ApiException(
                    ErrorCode.MFA_ALREADY_ENABLED,
                    "Multi-factor authentication is already enabled");
        }
        MfaFactor pending =
                findPendingFactor(owner)
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                ErrorCode.INVALID_MFA_CODE,
                                                "No pending multi-factor setup found"));

        Instant now = clock.instant();
        if (pending.getCreatedAt().plus(properties.getMfa().getEnrollmentTtl()).isBefore(now)) {
            mfaFactorRepository.delete(pending);
            mfaFactorRepository.flush();
            throw new ApiException(ErrorCode.INVALID_MFA_CODE, "Multi-factor setup has expired");
        }

        TotpParameters params = toParameters(pending);
        byte[] secret =
                keyEncryptionService.decrypt(pending.getSecretEncrypted(), associatedData(owner));
        OptionalLong acceptedStep =
                totpService.verify(
                        params,
                        secret,
                        code,
                        null,
                        properties.getMfa().getTotp().getAllowedDriftSteps());
        if (acceptedStep.isEmpty()) {
            throw new ApiException(ErrorCode.INVALID_MFA_CODE, "Invalid verification code");
        }

        pending.setStatus(MfaFactorStatus.ACTIVE);
        pending.setConfirmedAt(now);
        pending.setLastUsedStep(acceptedStep.getAsLong());
        mfaFactorRepository.saveAndFlush(pending);

        List<String> plaintextCodes = createAndSaveRecoveryCodes(pending, now);
        recordAudit(owner, AuditEventType.MFA_ENABLED, Map.of("method", pending.getType().name()));
        return plaintextCodes;
    }

    @Override
    @Transactional
    public List<String> regenerateRecoveryCodes(MfaOwner owner, String code) {
        MfaFactor active =
                findActiveFactor(owner)
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                ErrorCode.NOT_FOUND,
                                                "Multi-factor authentication is not enabled"));

        if (!verifyTotpInternal(owner, active, code)) {
            throw new ApiException(ErrorCode.INVALID_MFA_CODE, "Invalid verification code");
        }

        mfaRecoveryCodeRepository.deleteByFactorId(active.getId());
        mfaRecoveryCodeRepository.flush();

        List<String> plaintextCodes = createAndSaveRecoveryCodes(active, clock.instant());
        recordAudit(owner, AuditEventType.MFA_RECOVERY_CODES_REGENERATED, Map.of());
        return plaintextCodes;
    }

    @Override
    @Transactional
    public void disable(MfaOwner owner, MfaPolicy policy, String code, String recoveryCode) {
        if (policy == MfaPolicy.REQUIRED) {
            throw new ApiException(
                    ErrorCode.MFA_REQUIRED_BY_POLICY,
                    "Multi-factor authentication is required by policy");
        }
        MfaFactor active =
                findActiveFactor(owner)
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                ErrorCode.NOT_FOUND,
                                                "Multi-factor authentication is not enabled"));

        boolean hasCode = code != null && !code.isBlank();
        boolean hasRecovery = recoveryCode != null && !recoveryCode.isBlank();
        if (hasCode == hasRecovery) {
            throw new ApiException(
                    ErrorCode.VALIDATION_FAILED,
                    "Provide either a verification code or a recovery code");
        }

        boolean verified =
                hasCode
                        ? verifyTotpInternal(owner, active, code)
                        : verifyAndConsumeRecoveryCodeInternal(active, recoveryCode).isPresent();
        if (!verified) {
            throw new ApiException(ErrorCode.INVALID_MFA_CODE, "Invalid verification code");
        }

        deleteAllFactors(owner);
        recordAudit(owner, AuditEventType.MFA_DISABLED, Map.of("reason", "SELF"));
    }

    @Override
    @Transactional
    public boolean reset(MfaOwner owner, String reason) {
        Optional<MfaFactor> active = findActiveFactor(owner);
        if (active.isEmpty()) {
            deletePendingFactor(owner);
            return false;
        }
        deleteAllFactors(owner);
        recordAudit(owner, AuditEventType.MFA_DISABLED, Map.of("reason", reason));
        return true;
    }

    @Override
    @Transactional(readOnly = true)
    public boolean hasActiveFactor(MfaOwner owner) {
        return switch (owner) {
            case MfaOwner.AppManagerOwner(UUID appManagerId) ->
                    mfaFactorRepository.existsByAppManagerIdAndStatus(
                            appManagerId, MfaFactorStatus.ACTIVE);
            case MfaOwner.UserOwner(UUID appId, UUID userId) ->
                    mfaFactorRepository.existsByUserIdAndStatus(userId, MfaFactorStatus.ACTIVE);
        };
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<MfaFactor> findActiveFactor(MfaOwner owner) {
        return switch (owner) {
            case MfaOwner.AppManagerOwner(UUID appManagerId) ->
                    mfaFactorRepository.findByAppManagerIdAndStatus(
                            appManagerId, MfaFactorStatus.ACTIVE);
            case MfaOwner.UserOwner(UUID appId, UUID userId) ->
                    mfaFactorRepository.findByUserIdAndStatus(userId, MfaFactorStatus.ACTIVE);
        };
    }

    @Override
    @Transactional
    public boolean verifyTotp(MfaOwner owner, String code) {
        Optional<MfaFactor> active = findActiveFactor(owner);
        return active.isPresent() && verifyTotpInternal(owner, active.get(), code);
    }

    @Override
    @Transactional
    public OptionalInt verifyAndConsumeRecoveryCode(MfaOwner owner, String rawRecoveryCode) {
        Optional<MfaFactor> active = findActiveFactor(owner);
        if (active.isEmpty()) {
            return OptionalInt.empty();
        }
        return verifyAndConsumeRecoveryCodeInternal(active.get(), rawRecoveryCode);
    }

    private boolean verifyTotpInternal(MfaOwner owner, MfaFactor factor, String code) {
        TotpParameters params = toParameters(factor);
        byte[] secret =
                keyEncryptionService.decrypt(factor.getSecretEncrypted(), associatedData(owner));
        OptionalLong acceptedStep =
                totpService.verify(
                        params,
                        secret,
                        code,
                        factor.getLastUsedStep(),
                        properties.getMfa().getTotp().getAllowedDriftSteps());
        if (acceptedStep.isEmpty()) {
            return false;
        }
        factor.setLastUsedStep(acceptedStep.getAsLong());
        mfaFactorRepository.saveAndFlush(factor);
        return true;
    }

    private OptionalInt verifyAndConsumeRecoveryCodeInternal(
            MfaFactor factor, String rawRecoveryCode) {
        if (rawRecoveryCode == null || rawRecoveryCode.isBlank()) {
            return OptionalInt.empty();
        }
        String normalized = recoveryCodeGenerator.normalize(rawRecoveryCode);
        if (normalized.isEmpty()) {
            return OptionalInt.empty();
        }
        byte[] candidateHashBytes =
                recoveryCodeGenerator.hash(normalized).getBytes(StandardCharsets.US_ASCII);
        List<MfaRecoveryCode> unused =
                mfaRecoveryCodeRepository.findByFactorIdAndUsedAtIsNull(factor.getId());

        MfaRecoveryCode matched = null;
        for (MfaRecoveryCode code : unused) {
            byte[] storedHashBytes = code.getCodeHash().getBytes(StandardCharsets.US_ASCII);
            if (MessageDigest.isEqual(storedHashBytes, candidateHashBytes)) {
                matched = code;
            }
        }
        if (matched == null) {
            return OptionalInt.empty();
        }
        matched.setUsedAt(clock.instant());
        mfaRecoveryCodeRepository.saveAndFlush(matched);
        return OptionalInt.of(unused.size() - 1);
    }

    private List<String> createAndSaveRecoveryCodes(MfaFactor factor, Instant now) {
        List<String> plaintextCodes =
                recoveryCodeGenerator.generate(
                        properties.getMfa().getRecoveryCodeCount(),
                        properties.getMfa().getRecoveryCodeLength());
        List<MfaRecoveryCode> entities = new ArrayList<>(plaintextCodes.size());
        for (String plain : plaintextCodes) {
            String hash = recoveryCodeGenerator.hash(recoveryCodeGenerator.normalize(plain));
            entities.add(
                    MfaRecoveryCode.builder().factor(factor).codeHash(hash).createdAt(now).build());
        }
        mfaRecoveryCodeRepository.saveAllAndFlush(entities);
        return plaintextCodes;
    }

    private Optional<MfaFactor> findPendingFactor(MfaOwner owner) {
        return switch (owner) {
            case MfaOwner.AppManagerOwner(UUID appManagerId) ->
                    mfaFactorRepository.findByAppManagerIdAndStatus(
                            appManagerId, MfaFactorStatus.PENDING);
            case MfaOwner.UserOwner(UUID appId, UUID userId) ->
                    mfaFactorRepository.findByUserIdAndStatus(userId, MfaFactorStatus.PENDING);
        };
    }

    private void deletePendingFactor(MfaOwner owner) {
        switch (owner) {
            case MfaOwner.AppManagerOwner(UUID appManagerId) ->
                    mfaFactorRepository.deleteByAppManagerIdAndStatus(
                            appManagerId, MfaFactorStatus.PENDING);
            case MfaOwner.UserOwner(UUID appId, UUID userId) ->
                    mfaFactorRepository.deleteByUserIdAndStatus(userId, MfaFactorStatus.PENDING);
        }
    }

    private void deleteAllFactors(MfaOwner owner) {
        findActiveFactor(owner)
                .ifPresent(
                        factor -> {
                            mfaRecoveryCodeRepository.deleteByFactorId(factor.getId());
                            mfaRecoveryCodeRepository.flush();
                        });
        switch (owner) {
            case MfaOwner.AppManagerOwner(UUID appManagerId) ->
                    mfaFactorRepository.deleteByAppManagerId(appManagerId);
            case MfaOwner.UserOwner(UUID appId, UUID userId) ->
                    mfaFactorRepository.deleteByUserId(userId);
        }
        mfaFactorRepository.flush();
    }

    private void recordAudit(
            MfaOwner owner, AuditEventType eventType, Map<String, Object> details) {
        switch (owner) {
            case MfaOwner.AppManagerOwner(UUID appManagerId) ->
                    auditEventService.record(
                            null, null, eventType, "APP_MANAGER", appManagerId, details);
            case MfaOwner.UserOwner(UUID appId, UUID userId) -> {
                UUID tenantId =
                        userRepository
                                .findById(userId)
                                .map(u -> u.getTenant().getId())
                                .orElse(null);
                auditEventService.record(appId, tenantId, eventType, "USER", userId, details);
            }
        }
    }

    private TotpParameters toParameters(MfaFactor factor) {
        return new TotpParameters(
                factor.getAlgorithm(),
                factor.getDigits(),
                Duration.ofSeconds(factor.getPeriodSeconds()));
    }

    private String associatedData(MfaOwner owner) {
        return switch (owner) {
            case MfaOwner.AppManagerOwner(UUID appManagerId) -> "mfa:app_manager:" + appManagerId;
            case MfaOwner.UserOwner(UUID appId, UUID userId) -> "mfa:user:" + userId;
        };
    }
}
