package com.authvane.core.service.impl;

import com.authvane.core.controller.ApiException;
import com.authvane.core.controller.ErrorCode;
import com.authvane.core.model.App;
import com.authvane.core.model.Tenant;
import com.authvane.core.model.TenantStatus;
import com.authvane.core.model.User;
import com.authvane.core.model.UserRole;
import com.authvane.core.model.UserStatus;
import com.authvane.core.repository.TenantRepository;
import com.authvane.core.repository.UserRepository;
import com.authvane.core.repository.UserRoleRepository;
import java.time.Instant;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Shared tenant validation and initial user/role creation logic for self-registration paths. */
@Component
@RequiredArgsConstructor
class SelfRegistrationSupport {

    private final TenantRepository tenantRepository;
    private final UserRepository userRepository;
    private final UserRoleRepository userRoleRepository;

    Tenant requireSelfRegistrationTenant(UUID appId, String tenantSlug) {
        Tenant tenant =
                tenantRepository
                        .findByAppIdAndSlug(appId, tenantSlug)
                        .orElseThrow(
                                () -> new ApiException(ErrorCode.NOT_FOUND, "Tenant not found"));

        if (tenant.getStatus() == TenantStatus.INACTIVE || !tenant.isSelfRegistrationEnabled()) {
            throw new ApiException(
                    ErrorCode.SELF_REGISTRATION_DISABLED,
                    "Self-registration is disabled for this tenant");
        }
        return tenant;
    }

    User createRegisteredUser(
            App app,
            Tenant tenant,
            String normalizedEmail,
            String passwordHash,
            String firstName,
            String lastName,
            UserStatus status,
            Instant emailVerifiedAt) {
        User newUser =
                User.builder()
                        .app(app)
                        .tenant(tenant)
                        .email(normalizedEmail)
                        .passwordHash(passwordHash)
                        .firstName(truncate(firstName, 100))
                        .lastName(truncate(lastName, 100))
                        .status(status)
                        .emailVerifiedAt(emailVerifiedAt)
                        .build();

        User savedUser = userRepository.save(newUser);
        if (tenant.getDefaultRole() != null) {
            userRoleRepository.save(new UserRole(savedUser, tenant.getDefaultRole(), tenant));
        }
        return savedUser;
    }

    private static String truncate(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        return trimmed.length() <= maxLength ? trimmed : trimmed.substring(0, maxLength);
    }
}
