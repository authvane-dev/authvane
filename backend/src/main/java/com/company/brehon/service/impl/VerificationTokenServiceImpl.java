package com.company.brehon.service.impl;

import com.company.brehon.config.BrehonProperties;
import com.company.brehon.controller.ApiException;
import com.company.brehon.controller.ErrorCode;
import com.company.brehon.model.AppManager;
import com.company.brehon.model.User;
import com.company.brehon.model.VerificationToken;
import com.company.brehon.model.VerificationTokenType;
import com.company.brehon.repository.AppManagerRepository;
import com.company.brehon.repository.UserRepository;
import com.company.brehon.repository.VerificationTokenRepository;
import com.company.brehon.service.SecureTokenService;
import com.company.brehon.service.VerificationOwner;
import com.company.brehon.service.VerificationTokenService;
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

    public static final String INVALID_TOKEN_DETAIL =
            "The verification token is invalid or expired";

    private final VerificationTokenRepository verificationTokenRepository;
    private final UserRepository userRepository;
    private final AppManagerRepository appManagerRepository;
    private final SecureTokenService secureTokenGenerator;
    private final BrehonProperties brehonProperties;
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
            throw new ApiException(ErrorCode.INVALID_TOKEN, INVALID_TOKEN_DETAIL);
        }

        Instant now = clock.instant();
        String tokenHash = secureTokenGenerator.sha256Hex(rawToken.trim());

        VerificationToken token =
                verificationTokenRepository
                        .findByTokenHashForUpdate(tokenHash)
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                ErrorCode.INVALID_TOKEN, INVALID_TOKEN_DETAIL));

        if (token.getTokenType() != expectedType) {
            throw new ApiException(ErrorCode.INVALID_TOKEN, INVALID_TOKEN_DETAIL);
        }

        if (token.getUsedAt() != null) {
            throw new ApiException(ErrorCode.INVALID_TOKEN, INVALID_TOKEN_DETAIL);
        }

        if (now.isAfter(token.getExpiresAt())) {
            throw new ApiException(ErrorCode.INVALID_TOKEN, INVALID_TOKEN_DETAIL);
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
        BrehonProperties.Tokens tokens = brehonProperties.getTokens();
        return switch (type) {
            case EMAIL_VERIFICATION -> tokens.getEmailVerificationTtl();
            case PASSWORD_RESET -> tokens.getPasswordResetTtl();
            case INVITATION -> tokens.getInvitationTtl();
        };
    }
}
