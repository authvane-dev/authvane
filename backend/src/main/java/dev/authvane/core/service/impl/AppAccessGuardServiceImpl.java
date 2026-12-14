package dev.authvane.core.service.impl;

import dev.authvane.core.config.security.AppManagerPrincipal;
import dev.authvane.core.controller.ApiException;
import dev.authvane.core.controller.ErrorCode;
import dev.authvane.core.model.AppMembership;
import dev.authvane.core.model.AppMembershipStatus;
import dev.authvane.core.repository.AppMembershipRepository;
import dev.authvane.core.service.AppAccessGuardService;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AppAccessGuardServiceImpl implements AppAccessGuardService {

    private final AppMembershipRepository appMembershipRepository;

    /**
     * Ensures the current authenticated principal is an AppManager and has an ACTIVE membership in
     * the app. Returns the membership if valid, throws 403 Forbidden otherwise.
     */
    public AppMembership requireMember(UUID appId) {
        AppManagerPrincipal principal = getCurrentAppManagerPrincipal();
        return requireMember(appId, principal.appManagerId());
    }

    public AppMembership requireMember(UUID appId, UUID managerId) {
        Optional<AppMembership> membershipOpt =
                appMembershipRepository.findByAppIdAndAppManagerId(appId, managerId);
        if (membershipOpt.isEmpty()
                || membershipOpt.get().getStatus() != AppMembershipStatus.ACTIVE) {
            throw new ApiException(ErrorCode.FORBIDDEN, "Access to app is forbidden");
        }

        return membershipOpt.get();
    }

    /**
     * Ensures the current authenticated principal is an AppManager, has an ACTIVE membership in the
     * app, and is the Primary Owner. Throws 403 Forbidden otherwise.
     */
    public AppMembership requirePrimaryOwner(UUID appId) {
        AppMembership membership = requireMember(appId);
        if (!membership.isPrimaryOwner()) {
            throw new ApiException(ErrorCode.FORBIDDEN, "Primary owner privileges required");
        }
        return membership;
    }

    public AppManagerPrincipal getCurrentAppManagerPrincipal() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof AppManagerPrincipal amp) {
            return amp;
        }
        throw new ApiException(ErrorCode.FORBIDDEN, "Platform AppManager credentials required");
    }
}
