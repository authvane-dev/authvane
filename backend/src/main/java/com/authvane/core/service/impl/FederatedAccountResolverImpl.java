package com.authvane.core.service.impl;

import com.authvane.core.controller.ApiException;
import com.authvane.core.controller.ErrorCode;
import com.authvane.core.model.App;
import com.authvane.core.model.AuditEventType;
import com.authvane.core.model.AuditTargetType;
import com.authvane.core.model.IdentityProvider;
import com.authvane.core.model.Tenant;
import com.authvane.core.model.TenantStatus;
import com.authvane.core.model.User;
import com.authvane.core.model.UserIdentity;
import com.authvane.core.model.UserStatus;
import com.authvane.core.repository.UserIdentityRepository;
import com.authvane.core.repository.UserRepository;
import com.authvane.core.repository.VerificationTokenRepository;
import com.authvane.core.service.AuditEventService;
import com.authvane.core.service.ExternalIdentity;
import com.authvane.core.service.FederatedAccountResolver;
import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class FederatedAccountResolverImpl implements FederatedAccountResolver {

    private final UserIdentityRepository userIdentityRepository;
    private final UserRepository userRepository;
    private final VerificationTokenRepository verificationTokenRepository;
    private final SelfRegistrationSupport selfRegistrationSupport;
    private final AuditEventService auditEventService;
    private final Clock clock;

    @Override
    @Transactional
    public User resolveOrCreateUser(
            App app, IdentityProvider provider, ExternalIdentity identity, String tenantSlug) {
        // Rule 1: Existing (provider, sub) identity link
        Optional<UserIdentity> existingLink =
                userIdentityRepository.findByIdentityProviderIdAndProviderSubject(
                        provider.getId(), identity.subject());
        if (existingLink.isPresent()) {
            User linkedUser = existingLink.get().getUser();
            requireActiveUserAndTenant(linkedUser);
            return linkedUser;
        }

        String normalizedEmail = identity.email().trim().toLowerCase(Locale.ROOT);
        Optional<User> existingUserOpt =
                userRepository.findByAppIdAndEmail(app.getId(), normalizedEmail);

        if (existingUserOpt.isPresent()) {
            User existingUser = existingUserOpt.get();
            // Rule 6: Disabled user or inactive tenant
            requireActiveUserAndTenant(existingUser);

            // Rule 2: ACTIVE account with password -> reject
            if (existingUser.getStatus() == UserStatus.ACTIVE) {
                if (existingUser.getPasswordHash() != null) {
                    throw new ApiException(
                            ErrorCode.ACCOUNT_EXISTS_USE_PASSWORD,
                            "An active account with a password already uses this email");
                }
                linkIdentityAndAudit(app, existingUser, provider, identity.subject(), false);
                return existingUser;
            }

            // Rule 3 & 4: PENDING_VERIFICATION or INVITED -> activate, clear password, invalidate
            // tokens, link
            if (existingUser.getStatus() == UserStatus.PENDING_VERIFICATION
                    || existingUser.getStatus() == UserStatus.INVITED) {
                Instant now = clock.instant();
                existingUser.setPasswordHash(null);
                existingUser.setEmailVerifiedAt(now);
                existingUser.setStatus(UserStatus.ACTIVE);
                populateMissingNames(existingUser, identity);
                User saved = userRepository.save(existingUser);
                verificationTokenRepository.invalidateAllUnusedByUserId(saved.getId(), now);
                linkIdentityAndAudit(app, saved, provider, identity.subject(), false);
                return saved;
            }

            throw new ApiException(ErrorCode.ACCOUNT_DISABLED, "Account cannot sign in");
        }

        // Rule 5: No user exists -> self-registration with required tenant_slug
        if (tenantSlug == null || tenantSlug.isBlank()) {
            throw new ApiException(
                    ErrorCode.REGISTRATION_REQUIRED,
                    "Tenant selection is required for registration");
        }

        Tenant tenant =
                selfRegistrationSupport.requireSelfRegistrationTenant(
                        app.getId(), tenantSlug.trim());
        User createdUser =
                selfRegistrationSupport.createRegisteredUser(
                        app,
                        tenant,
                        normalizedEmail,
                        null,
                        identity.givenName(),
                        identity.familyName(),
                        UserStatus.ACTIVE,
                        clock.instant());
        linkIdentityAndAudit(app, createdUser, provider, identity.subject(), true);
        return createdUser;
    }

    private void requireActiveUserAndTenant(User user) {
        if (user.getStatus() == UserStatus.DISABLED
                || (user.getTenant() != null
                        && user.getTenant().getStatus() == TenantStatus.INACTIVE)) {
            throw new ApiException(ErrorCode.ACCOUNT_DISABLED, "Account or tenant is disabled");
        }
    }

    private void populateMissingNames(User user, ExternalIdentity identity) {
        if ((user.getFirstName() == null || user.getFirstName().isBlank())
                && identity.givenName() != null
                && !identity.givenName().isBlank()) {
            String trimmed = identity.givenName().trim();
            user.setFirstName(trimmed.length() <= 100 ? trimmed : trimmed.substring(0, 100));
        }
        if ((user.getLastName() == null || user.getLastName().isBlank())
                && identity.familyName() != null
                && !identity.familyName().isBlank()) {
            String trimmed = identity.familyName().trim();
            user.setLastName(trimmed.length() <= 100 ? trimmed : trimmed.substring(0, 100));
        }
    }

    private void linkIdentityAndAudit(
            App app, User user, IdentityProvider provider, String subject, boolean userCreated) {
        userIdentityRepository.save(
                UserIdentity.builder()
                        .user(user)
                        .app(app)
                        .identityProvider(provider)
                        .providerSubject(subject)
                        .build());

        auditEventService.record(
                app.getId(),
                user.getTenant().getId(),
                AuditEventType.IDENTITY_LINKED,
                AuditTargetType.USER,
                user.getId(),
                Map.of(
                        "providerAlias",
                        provider.getAlias(),
                        "identityProviderId",
                        provider.getId().toString(),
                        "userCreated",
                        userCreated));
    }
}
