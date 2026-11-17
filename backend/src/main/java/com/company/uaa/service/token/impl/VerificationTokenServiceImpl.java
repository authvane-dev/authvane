package com.company.uaa.service.token.impl;

import com.company.uaa.config.UaaProperties;
import com.company.uaa.controller.error.ApiException;
import com.company.uaa.controller.error.ErrorCode;
import com.company.uaa.model.entity.AppManager;
import com.company.uaa.model.entity.User;
import com.company.uaa.model.entity.VerificationToken;
import com.company.uaa.model.enums.VerificationTokenType;
import com.company.uaa.repository.AppManagerRepository;
import com.company.uaa.repository.UserRepository;
import com.company.uaa.repository.VerificationTokenRepository;
import com.company.uaa.service.SecureTokenService;
import com.company.uaa.service.token.VerificationOwner;
import com.company.uaa.service.token.VerificationTokenService;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class VerificationTokenServiceImpl implements VerificationTokenService {

    private final VerificationTokenRepository verificationTokenRepository;
    private final UserRepository userRepository;
    private final AppManagerRepository appManagerRepository;
    private final SecureTokenService secureTokenGenerator;
    private final UaaProperties uaaProperties;
    private final Clock clock;

    /**
     * Issues a new verification token for the specified owner and type. Invalidates any previously
     * issued, unused tokens of the same type for this owner.
     *
     * @return raw unhashed token string
     */
    @Transactional
    public String issue(VerificationTokenType type, VerificationOwner owner) {
        Instant now = clock.instant();

        // Invalidate old unused tokens for this owner & type
        if (owner instanceof VerificationOwner.UserOwner userOwner) {
            verificationTokenRepository.invalidateUnusedByUserIdAndType(
                    userOwner.userId(), type, now);
        } else if (owner instanceof VerificationOwner.AppManagerOwner managerOwner) {
            verificationTokenRepository.invalidateUnusedByAppManagerIdAndType(
                    managerOwner.appManagerId(), type, now);
        }

        String rawToken = secureTokenGenerator.generate256BitToken();
        String tokenHash = secureTokenGenerator.sha256Hex(rawToken);

        Duration ttl = resolveTtl(type);
        Instant expiresAt = now.plus(ttl);

        User userRef = null;
        AppManager managerRef = null;

        if (owner instanceof VerificationOwner.UserOwner userOwner) {
            userRef = userRepository.getReferenceById(userOwner.userId());
        } else if (owner instanceof VerificationOwner.AppManagerOwner managerOwner) {
            managerRef = appManagerRepository.getReferenceById(managerOwner.appManagerId());
        }

        VerificationToken entity =
                VerificationToken.builder()
                        .tokenHash(tokenHash)
                        .tokenType(type)
                        .user(userRef)
                        .appManager(managerRef)
                        .expiresAt(expiresAt)
                        .build();

        verificationTokenRepository.saveAndFlush(entity);
        return rawToken;
    }

    /**
     * Consumes a verification token atomically. Throws INVALID_TOKEN if token does not exist, type
     * mismatches, is expired, or already used.
     *
     * @return the token owner
     */
    @Transactional
    public VerificationOwner consume(VerificationTokenType expectedType, String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            throw new ApiException(ErrorCode.INVALID_TOKEN, "Verification token cannot be empty");
        }

        Instant now = clock.instant();
        String tokenHash = secureTokenGenerator.sha256Hex(rawToken.trim());

        VerificationToken token =
                verificationTokenRepository
                        .findByTokenHashForUpdate(tokenHash)
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                ErrorCode.INVALID_TOKEN,
                                                "Invalid or expired verification token"));

        if (token.getTokenType() != expectedType) {
            throw new ApiException(ErrorCode.INVALID_TOKEN, "Invalid verification token type");
        }

        if (token.getUsedAt() != null) {
            throw new ApiException(
                    ErrorCode.INVALID_TOKEN, "Verification token has already been used");
        }

        if (now.isAfter(token.getExpiresAt())) {
            throw new ApiException(ErrorCode.INVALID_TOKEN, "Verification token has expired");
        }

        token.setUsedAt(now);
        verificationTokenRepository.saveAndFlush(token);

        if (token.getUser() != null) {
            return new VerificationOwner.UserOwner(token.getUser().getId());
        } else if (token.getAppManager() != null) {
            return new VerificationOwner.AppManagerOwner(token.getAppManager().getId());
        } else {
            throw new IllegalStateException(
                    "Verification token has neither user nor appManager owner");
        }
    }

    private Duration resolveTtl(VerificationTokenType type) {
        UaaProperties.Tokens tokens = uaaProperties.getTokens();
        return switch (type) {
            case EMAIL_VERIFICATION -> tokens.getEmailVerificationTtl();
            case PASSWORD_RESET -> tokens.getPasswordResetTtl();
            case INVITATION -> tokens.getInvitationTtl();
        };
    }
}
