package com.company.uaa.service;

import com.company.uaa.dto.*;
import com.company.uaa.model.App;
import com.company.uaa.model.AppManager;
import com.company.uaa.model.User;
import com.company.uaa.repository.AppManagerRepository;
import com.company.uaa.repository.AppRepository;
import com.company.uaa.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@Transactional
public class AuthenticationService {

    private final AppRepository appRepository;
    private final AppManagerRepository appManagerRepository;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public AuthenticationService(AppRepository appRepository,
                                 AppManagerRepository appManagerRepository,
                                 UserRepository userRepository,
                                 PasswordEncoder passwordEncoder) {
        this.appRepository = appRepository;
        this.appManagerRepository = appManagerRepository;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    public AuthResponse login(LoginRequest request) {
        // App Manager Platform-level login or Tenant User login
        if (request.appSlug() == null || request.appSlug().isBlank()) {
            AppManager manager = appManagerRepository.findByEmail(request.email())
                    .orElseThrow(() -> new IllegalArgumentException("Invalid email or password"));

            if (manager.getPasswordHash() == null || !passwordEncoder.matches(request.password(), manager.getPasswordHash())) {
                throw new IllegalArgumentException("Invalid email or password");
            }

            if (!"ACTIVE".equals(manager.getStatus())) {
                throw new IllegalStateException("Account is not active");
            }

            UserInfoDto userInfo = new UserInfoDto(
                    manager.getId(),
                    manager.getEmail(),
                    manager.getFirstName(),
                    manager.getLastName(),
                    List.of("APP_MANAGER"),
                    null,
                    null
            );

            return new AuthResponse(
                    "dummy-access-token-" + UUID.randomUUID(),
                    "dummy-refresh-token-" + UUID.randomUUID(),
                    "Bearer",
                    600,
                    userInfo
            );
        } else {
            App app = appRepository.findBySlug(request.appSlug())
                    .orElseThrow(() -> new IllegalArgumentException("Invalid email or password"));

            User user = userRepository.findByAppIdAndEmail(app.getId(), request.email())
                    .orElseThrow(() -> new IllegalArgumentException("Invalid email or password"));

            if (user.getPasswordHash() == null || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
                throw new IllegalArgumentException("Invalid email or password");
            }

            UserInfoDto userInfo = new UserInfoDto(
                    user.getId(),
                    user.getEmail(),
                    user.getFirstName(),
                    user.getLastName(),
                    List.of("END_USER"),
                    user.getTenantId(),
                    user.getAppId()
            );

            return new AuthResponse(
                    "dummy-access-token-" + UUID.randomUUID(),
                    "dummy-refresh-token-" + UUID.randomUUID(),
                    "Bearer",
                    600,
                    userInfo
            );
        }
    }

    public AuthResponse refreshToken(RefreshTokenRequest request) {
        return new AuthResponse(
                "new-access-token-" + UUID.randomUUID(),
                "new-refresh-token-" + UUID.randomUUID(),
                "Bearer",
                600,
                null
        );
    }

    public void logout(LogoutRequest request) {
        // Revoke token session
    }

    public MessageResponse requestPasswordReset(PasswordResetInitRequest request) {
        return new MessageResponse("If your email is registered, you will receive password reset instructions.");
    }

    public MessageResponse confirmPasswordReset(PasswordResetConfirmRequest request) {
        return new MessageResponse("Password has been reset successfully.");
    }
}
