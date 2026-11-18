package com.company.uaa.controller.management;

import com.company.uaa.config.security.AppManagerPrincipal;
import com.company.uaa.controller.access.Access;
import com.company.uaa.controller.access.AccessRule;
import com.company.uaa.dto.manager.InviteManagerRequest;
import com.company.uaa.dto.manager.ManagerResponse;
import com.company.uaa.service.access.AppAccessGuardService;
import com.company.uaa.service.manager.AppManagerInvitationService;
import com.company.uaa.service.manager.AppManagerMembershipService;
import com.company.uaa.service.manager.OwnershipTransferService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/apps/{appId}/managers")
@RequiredArgsConstructor
@Tag(
        name = "App Manager Management",
        description =
                "Endpoints for inviting, listing, removing app managers, and transferring ownership")
public class AppManagerController {

    private final AppAccessGuardService appAccessGuard;
    private final AppManagerInvitationService appManagerInvitationService;
    private final AppManagerMembershipService appManagerMembershipService;
    private final OwnershipTransferService ownershipTransferService;

    @Access(AccessRule.APP_MEMBER)
    @GetMapping
    @Operation(summary = "List all managers of an application")
    public ResponseEntity<List<ManagerResponse>> listManagers(@PathVariable("appId") UUID appId) {
        List<ManagerResponse> managers = appManagerMembershipService.listManagers(appId);
        return ResponseEntity.ok(managers);
    }

    @Access(AccessRule.APP_MEMBER)
    @PostMapping
    @Operation(summary = "Invite a new or existing manager to the application")
    public ResponseEntity<ManagerResponse> inviteManager(
            @PathVariable("appId") UUID appId, @Valid @RequestBody InviteManagerRequest request) {
        AppManagerPrincipal principal = appAccessGuard.getCurrentAppManagerPrincipal();

        ManagerResponse response =
                appManagerInvitationService.inviteManager(appId, principal.appManagerId(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @Access(AccessRule.APP_MEMBER)
    @DeleteMapping("/{appManagerId}")
    @Operation(summary = "Remove a manager from the application or leave the application")
    public ResponseEntity<Void> removeManager(
            @PathVariable("appId") UUID appId, @PathVariable("appManagerId") UUID appManagerId) {
        AppManagerPrincipal principal = appAccessGuard.getCurrentAppManagerPrincipal();

        appManagerMembershipService.removeManager(appId, principal.appManagerId(), appManagerId);
        return ResponseEntity.noContent().build();
    }

    @Access(AccessRule.APP_PRIMARY_OWNER)
    @PostMapping("/{appManagerId}/transfer-ownership")
    @Operation(summary = "Transfer primary ownership of the application to another active member")
    public ResponseEntity<Void> transferOwnership(
            @PathVariable("appId") UUID appId, @PathVariable("appManagerId") UUID appManagerId) {
        AppManagerPrincipal principal = appAccessGuard.getCurrentAppManagerPrincipal();

        ownershipTransferService.transferOwnership(appId, principal.appManagerId(), appManagerId);
        return ResponseEntity.noContent().build();
    }
}
