package dev.authvane.core.controller;

import dev.authvane.core.config.security.AppManagerPrincipal;
import dev.authvane.core.config.security.AppUserPrincipal;
import dev.authvane.core.dto.MeResponse;
import dev.authvane.core.model.AppManager;
import dev.authvane.core.model.BuiltInRoles;
import dev.authvane.core.model.User;
import dev.authvane.core.repository.AppManagerRepository;
import dev.authvane.core.repository.UserRepository;
import dev.authvane.core.repository.UserRoleRepository;
import dev.authvane.core.service.MfaFactorService;
import dev.authvane.core.service.MfaOwner;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/me")
@RequiredArgsConstructor
@Tag(name = "Me", description = "Current authenticated principal information")
public class MeController {

    private final AppManagerRepository appManagerRepository;
    private final UserRepository userRepository;
    private final UserRoleRepository userRoleRepository;
    private final MfaFactorService mfaFactorService;

    @Transactional(readOnly = true)
    @Access(AccessRule.AUTHENTICATED)
    @GetMapping
    @Operation(summary = "Get current authenticated principal")
    public ResponseEntity<MeResponse> me(Authentication authentication) {
        if (authentication == null) {
            throw new ApiException(ErrorCode.UNAUTHORIZED, "Authentication required");
        }

        Object principal = authentication.getPrincipal();
        if (principal instanceof AppManagerPrincipal amp) {
            Optional<AppManager> managerOpt = appManagerRepository.findById(amp.appManagerId());
            if (managerOpt.isEmpty()) {
                throw new ApiException(ErrorCode.UNAUTHORIZED, "App Manager account not found");
            }
            AppManager manager = managerOpt.get();
            boolean mfaEnabled =
                    mfaFactorService.hasActiveFactor(new MfaOwner.AppManagerOwner(manager.getId()));
            return ResponseEntity.ok(
                    MeResponse.builder()
                            .principalType("APP_MANAGER")
                            .id(manager.getId().toString())
                            .email(manager.getEmail())
                            .firstName(manager.getFirstName())
                            .lastName(manager.getLastName())
                            .mfaEnabled(mfaEnabled)
                            .build());
        } else if (principal instanceof AppUserPrincipal aup) {
            Optional<User> userOpt = userRepository.findByIdWithAppAndTenant(aup.userId());
            if (userOpt.isEmpty()) {
                throw new ApiException(ErrorCode.UNAUTHORIZED, "User account not found");
            }
            User user = userOpt.get();
            List<String> roleNames = userRoleRepository.findRoleNamesByUserId(user.getId());
            boolean isTenantManager = roleNames.contains(BuiltInRoles.TENANT_MANAGER);

            return ResponseEntity.ok(
                    MeResponse.builder()
                            .principalType("USER")
                            .id(user.getId().toString())
                            .email(user.getEmail())
                            .firstName(user.getFirstName())
                            .lastName(user.getLastName())
                            .appId(user.getApp().getId().toString())
                            .appSlug(user.getApp().getSlug())
                            .tenantId(user.getTenant().getId().toString())
                            .tenantName(user.getTenant().getName())
                            .roles(roleNames)
                            .isTenantManager(isTenantManager)
                            .build());
        }

        return ResponseEntity.ok(MeResponse.builder().principalType("UNKNOWN").build());
    }
}
