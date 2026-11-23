package com.company.brehon.controller;

import com.company.brehon.config.security.AppManagerPrincipal;
import com.company.brehon.dto.*;
import com.company.brehon.service.AppAccessGuardService;
import com.company.brehon.service.ClientManagementService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/apps/{appId}/clients")
@RequiredArgsConstructor
@Tag(
        name = "Client Management",
        description = "Endpoints for managing confidential and public clients of an application")
public class ClientController {

    private static final Sort CLIENTS_SORT = Sort.by("createdAt").ascending();

    private final AppAccessGuardService appAccessGuard;
    private final ClientManagementService clientManagementService;

    @Access(AccessRule.APP_MEMBER)
    @GetMapping
    @Operation(summary = "List all clients of an application")
    public ResponseEntity<PagedResponse<ClientResponse>> listClients(
            @PathVariable("appId") UUID appId, @PageableDefault(size = 20) Pageable pageable) {
        Pageable validatedPageable = PageRequests.fixedSort(pageable, CLIENTS_SORT);
        PagedResponse<ClientResponse> clients =
                clientManagementService.listClients(appId, validatedPageable);
        return ResponseEntity.ok(clients);
    }

    @Access(AccessRule.APP_MEMBER)
    @GetMapping("/{clientId}")
    @Operation(summary = "Get a client by ID")
    public ResponseEntity<ClientResponse> getClient(
            @PathVariable("appId") UUID appId, @PathVariable("clientId") String clientId) {
        ClientResponse client = clientManagementService.getClient(appId, clientId);
        return ResponseEntity.ok(client);
    }

    @Access(AccessRule.APP_MEMBER)
    @PostMapping
    @Operation(summary = "Create a new client for an application")
    public ResponseEntity<ClientCreatedResponse> createClient(
            @PathVariable("appId") UUID appId, @Valid @RequestBody CreateClientRequest request) {
        AppManagerPrincipal principal = appAccessGuard.getCurrentAppManagerPrincipal();

        ClientCreatedResponse response =
                clientManagementService.createClient(appId, principal.appManagerId(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @Access(AccessRule.APP_MEMBER)
    @PatchMapping("/{clientId}")
    @Operation(summary = "Update client name and allowed origins")
    public ResponseEntity<ClientResponse> updateClient(
            @PathVariable("appId") UUID appId,
            @PathVariable("clientId") String clientId,
            @Valid @RequestBody UpdateClientRequest request) {
        AppManagerPrincipal principal = appAccessGuard.getCurrentAppManagerPrincipal();

        ClientResponse response =
                clientManagementService.updateClient(
                        appId, principal.appManagerId(), clientId, request);
        return ResponseEntity.ok(response);
    }

    @Access(AccessRule.APP_MEMBER)
    @PostMapping("/{clientId}/rotate-secret")
    @Operation(summary = "Rotate confidential client secret")
    public ResponseEntity<ClientSecretResponse> rotateSecret(
            @PathVariable("appId") UUID appId, @PathVariable("clientId") String clientId) {
        AppManagerPrincipal principal = appAccessGuard.getCurrentAppManagerPrincipal();

        ClientSecretResponse response =
                clientManagementService.rotateSecret(appId, principal.appManagerId(), clientId);
        return ResponseEntity.ok(response);
    }

    @Access(AccessRule.APP_MEMBER)
    @PostMapping("/{clientId}/disable")
    @Operation(summary = "Disable client and revoke active refresh tokens")
    public ResponseEntity<Void> disableClient(
            @PathVariable("appId") UUID appId, @PathVariable("clientId") String clientId) {
        AppManagerPrincipal principal = appAccessGuard.getCurrentAppManagerPrincipal();

        clientManagementService.disableClient(appId, principal.appManagerId(), clientId);
        return ResponseEntity.noContent().build();
    }

    @Access(AccessRule.APP_MEMBER)
    @PostMapping("/{clientId}/enable")
    @Operation(summary = "Enable client")
    public ResponseEntity<Void> enableClient(
            @PathVariable("appId") UUID appId, @PathVariable("clientId") String clientId) {
        AppManagerPrincipal principal = appAccessGuard.getCurrentAppManagerPrincipal();

        clientManagementService.enableClient(appId, principal.appManagerId(), clientId);
        return ResponseEntity.noContent().build();
    }

    @Access(AccessRule.APP_MEMBER)
    @DeleteMapping("/{clientId}")
    @Operation(summary = "Delete client")
    public ResponseEntity<Void> deleteClient(
            @PathVariable("appId") UUID appId, @PathVariable("clientId") String clientId) {
        AppManagerPrincipal principal = appAccessGuard.getCurrentAppManagerPrincipal();

        clientManagementService.deleteClient(appId, principal.appManagerId(), clientId);
        return ResponseEntity.noContent().build();
    }
}
