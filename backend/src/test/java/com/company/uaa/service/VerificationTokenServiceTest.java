package com.company.uaa.service.token;

import static org.junit.jupiter.api.Assertions.*;

import com.company.uaa.config.UaaProperties;
import com.company.uaa.controller.error.ApiException;
import com.company.uaa.controller.error.ErrorCode;
import com.company.uaa.model.entity.App;
import com.company.uaa.model.entity.Tenant;
import com.company.uaa.model.entity.User;
import com.company.uaa.model.enums.AppStatus;
import com.company.uaa.model.enums.TenantStatus;
import com.company.uaa.model.enums.UserStatus;
import com.company.uaa.model.enums.VerificationTokenType;
import com.company.uaa.repository.AppManagerRepository;
import com.company.uaa.repository.AppRepository;
import com.company.uaa.repository.TenantRepository;
import com.company.uaa.repository.UserRepository;
import com.company.uaa.repository.VerificationTokenRepository;
import com.company.uaa.service.SecureTokenService;
import com.company.uaa.service.token.impl.VerificationTokenServiceImpl;
import com.company.uaa.support.IntegrationTest;
import com.company.uaa.support.MutableClock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@IntegrationTest
class VerificationTokenServiceTest {

    @Autowired private VerificationTokenService verificationTokenService;

    @Autowired private VerificationTokenRepository verificationTokenRepository;

    @Autowired private UserRepository userRepository;

    @Autowired private AppRepository appRepository;

    @Autowired private TenantRepository tenantRepository;

    @Autowired private AppManagerRepository appManagerRepository;

    @Autowired private SecureTokenService secureTokenGenerator;

    @Autowired private UaaProperties uaaProperties;

    @Autowired
    private org.springframework.transaction.support.TransactionTemplate transactionTemplate;

    private User createTestUser() {
        App app =
                appRepository.save(
                        App.builder()
                                .slug("vt-app-" + UUID.randomUUID())
                                .name("VT App")
                                .status(AppStatus.ACTIVE)
                                .build());

        Tenant tenant =
                tenantRepository.save(
                        Tenant.builder()
                                .app(app)
                                .slug("vt-tenant-" + UUID.randomUUID())
                                .name("VT Tenant")
                                .status(TenantStatus.ACTIVE)
                                .build());

        return userRepository.save(
                User.builder()
                        .app(app)
                        .tenant(tenant)
                        .email("vt-user-" + UUID.randomUUID() + "@example.com")
                        .passwordHash("argon2id$dummy")
                        .status(UserStatus.ACTIVE)
                        .build());
    }

    @Test
    @DisplayName("Generated token can be consumed once; second consumption fails")
    void testTokenConsumedOnce() {
        User user = createTestUser();
        VerificationOwner.UserOwner owner = new VerificationOwner.UserOwner(user.getId());

        String rawToken =
                verificationTokenService.issue(VerificationTokenType.EMAIL_VERIFICATION, owner);
        assertNotNull(rawToken);

        // First consume -> succeeds
        VerificationOwner consumedOwner =
                verificationTokenService.consume(
                        VerificationTokenType.EMAIL_VERIFICATION, rawToken);
        assertEquals(owner, consumedOwner);

        // Second consume -> fails
        ApiException ex =
                assertThrows(
                        ApiException.class,
                        () -> {
                            verificationTokenService.consume(
                                    VerificationTokenType.EMAIL_VERIFICATION, rawToken);
                        });
        assertEquals(ErrorCode.INVALID_TOKEN, ex.getErrorCode());
    }

    @Test
    @DisplayName("Expired token cannot be consumed")
    void testExpiredTokenCannotBeConsumed() {
        User user = createTestUser();
        VerificationOwner.UserOwner owner = new VerificationOwner.UserOwner(user.getId());

        MutableClock mutableClock = new MutableClock(Instant.now());
        VerificationTokenService serviceWithClock =
                new VerificationTokenServiceImpl(
                        verificationTokenRepository,
                        userRepository,
                        null,
                        secureTokenGenerator,
                        uaaProperties,
                        mutableClock);

        String rawToken =
                transactionTemplate.execute(
                        status ->
                                serviceWithClock.issue(
                                        VerificationTokenType.PASSWORD_RESET, owner));

        // Advance clock past password reset TTL (15m + 1m = 16m)
        mutableClock.advance(Duration.ofMinutes(16));

        ApiException ex =
                assertThrows(
                        ApiException.class,
                        () -> {
                            transactionTemplate.execute(
                                    status -> {
                                        serviceWithClock.consume(
                                                VerificationTokenType.PASSWORD_RESET, rawToken);
                                        return null;
                                    });
                        });
        assertEquals(ErrorCode.INVALID_TOKEN, ex.getErrorCode());
    }

    @Test
    @DisplayName("Issuing a new token for the same type invalidates the previous one")
    void testNewTokenInvalidatesPreviousOne() {
        User user = createTestUser();
        VerificationOwner.UserOwner owner = new VerificationOwner.UserOwner(user.getId());

        String firstToken =
                verificationTokenService.issue(VerificationTokenType.PASSWORD_RESET, owner);
        String secondToken =
                verificationTokenService.issue(VerificationTokenType.PASSWORD_RESET, owner);

        assertNotEquals(firstToken, secondToken);

        // First token should fail because it was invalidated by the second issue
        ApiException ex =
                assertThrows(
                        ApiException.class,
                        () -> {
                            verificationTokenService.consume(
                                    VerificationTokenType.PASSWORD_RESET, firstToken);
                        });
        assertEquals(ErrorCode.INVALID_TOKEN, ex.getErrorCode());

        // Second token should succeed
        VerificationOwner consumed =
                verificationTokenService.consume(VerificationTokenType.PASSWORD_RESET, secondToken);
        assertEquals(owner, consumed);
    }

    @Test
    @DisplayName("Password reset token cannot be consumed as invitation token")
    void testTypeMismatchFails() {
        User user = createTestUser();
        VerificationOwner.UserOwner owner = new VerificationOwner.UserOwner(user.getId());

        String resetToken =
                verificationTokenService.issue(VerificationTokenType.PASSWORD_RESET, owner);

        ApiException ex =
                assertThrows(
                        ApiException.class,
                        () -> {
                            verificationTokenService.consume(
                                    VerificationTokenType.INVITATION, resetToken);
                        });
        assertEquals(ErrorCode.INVALID_TOKEN, ex.getErrorCode());
    }

    @Test
    @DisplayName("All failure modes return same detail: unknown, used, expired, wrong type")
    void allFailureModesReturnSameDetail() {
        User user = createTestUser();
        VerificationOwner.UserOwner owner = new VerificationOwner.UserOwner(user.getId());

        MutableClock mutableClock = new MutableClock(Instant.now());
        VerificationTokenService serviceWithClock =
                new VerificationTokenServiceImpl(
                        verificationTokenRepository,
                        userRepository,
                        appManagerRepository,
                        secureTokenGenerator,
                        uaaProperties,
                        mutableClock);

        // 1. Unknown token
        ApiException exUnknown =
                assertThrows(
                        ApiException.class,
                        () ->
                                transactionTemplate.execute(
                                        status ->
                                                serviceWithClock.consume(
                                                        VerificationTokenType.EMAIL_VERIFICATION,
                                                        "unknown-raw-token")));
        assertEquals(VerificationTokenServiceImpl.INVALID_TOKEN_DETAIL, exUnknown.getMessage());

        // 2. Used token
        String rawToken =
                transactionTemplate.execute(
                        status ->
                                serviceWithClock.issue(
                                        VerificationTokenType.EMAIL_VERIFICATION, owner));
        transactionTemplate.execute(
                status -> {
                    serviceWithClock.consume(VerificationTokenType.EMAIL_VERIFICATION, rawToken);
                    return null;
                });

        ApiException exUsed =
                assertThrows(
                        ApiException.class,
                        () ->
                                transactionTemplate.execute(
                                        status ->
                                                serviceWithClock.consume(
                                                        VerificationTokenType.EMAIL_VERIFICATION,
                                                        rawToken)));
        assertEquals(VerificationTokenServiceImpl.INVALID_TOKEN_DETAIL, exUsed.getMessage());

        // 3. Expired token
        String expiredToken =
                transactionTemplate.execute(
                        status ->
                                serviceWithClock.issue(
                                        VerificationTokenType.EMAIL_VERIFICATION, owner));
        mutableClock.advance(Duration.ofDays(2)); // TTL is 24 hours

        ApiException exExpired =
                assertThrows(
                        ApiException.class,
                        () ->
                                transactionTemplate.execute(
                                        status ->
                                                serviceWithClock.consume(
                                                        VerificationTokenType.EMAIL_VERIFICATION,
                                                        expiredToken)));
        assertEquals(VerificationTokenServiceImpl.INVALID_TOKEN_DETAIL, exExpired.getMessage());

        // 4. Wrong type
        String typeToken =
                transactionTemplate.execute(
                        status ->
                                serviceWithClock.issue(
                                        VerificationTokenType.PASSWORD_RESET, owner));
        ApiException exType =
                assertThrows(
                        ApiException.class,
                        () ->
                                transactionTemplate.execute(
                                        status ->
                                                serviceWithClock.consume(
                                                        VerificationTokenType.INVITATION,
                                                        typeToken)));
        assertEquals(VerificationTokenServiceImpl.INVALID_TOKEN_DETAIL, exType.getMessage());
    }
}
