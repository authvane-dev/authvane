package com.brehon.core.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.brehon.core.model.App;
import com.brehon.core.model.AppManager;
import com.brehon.core.model.AppManagerStatus;
import com.brehon.core.model.AppStatus;
import com.brehon.core.model.Client;
import com.brehon.core.model.ClientStatus;
import com.brehon.core.model.ClientType;
import com.brehon.core.model.Tenant;
import com.brehon.core.model.TenantStatus;
import com.brehon.core.model.User;
import com.brehon.core.model.UserStatus;
import com.brehon.core.repository.AppManagerRepository;
import com.brehon.core.repository.AppRepository;
import com.brehon.core.repository.ClientRepository;
import com.brehon.core.repository.TenantRepository;
import com.brehon.core.repository.UserRepository;
import com.brehon.core.service.AccessTokenIssuerService;
import com.brehon.core.service.SigningKeyService;
import com.brehon.core.support.IntegrationTest;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
@AutoConfigureMockMvc
class MeControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private AppManagerRepository appManagerRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private AppRepository appRepository;
    @Autowired private TenantRepository tenantRepository;
    @Autowired private ClientRepository clientRepository;
    @Autowired private AccessTokenIssuerService accessTokenIssuer;
    @Autowired private SigningKeyService signingKeyService;

    @Test
    @DisplayName(
            "App Manager deleted after token issuance returns 401 Problem Details with code=unauthorized")
    void testAppManagerDeletedReturnsProblemDetails() throws Exception {
        AppManager manager =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("deleted-manager-" + UUID.randomUUID() + "@example.com")
                                .passwordHash("hash")
                                .firstName("Deleted")
                                .lastName("Manager")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        String token = accessTokenIssuer.issueForAppManager(manager).tokenValue();

        // Delete manager from database
        appManagerRepository.delete(manager);

        mockMvc.perform(get("/api/v1/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.CONTENT_TYPE, "application/problem+json"))
                .andExpect(jsonPath("$.code").value("unauthorized"));
    }

    @Test
    @DisplayName(
            "Tenant user deleted after token issuance returns 401 Problem Details with code=unauthorized")
    void testTenantUserDeletedReturnsProblemDetails() throws Exception {
        App app =
                appRepository.save(
                        App.builder()
                                .name("Me App")
                                .slug("me-app-" + UUID.randomUUID())
                                .status(AppStatus.ACTIVE)
                                .build());

        signingKeyService.createActiveKey(app.getId());

        Tenant tenant =
                tenantRepository.save(
                        Tenant.builder()
                                .app(app)
                                .name("Me Tenant")
                                .slug("me-tenant-" + UUID.randomUUID())
                                .status(TenantStatus.ACTIVE)
                                .build());

        Client client =
                clientRepository.save(
                        Client.builder()
                                .app(app)
                                .clientId("me-client-" + UUID.randomUUID())
                                .clientType(ClientType.PUBLIC)
                                .name("Me Web Client")
                                .status(ClientStatus.ACTIVE)
                                .allowedOrigins(List.of("http://localhost:4200"))
                                .builtIn(false)
                                .build());

        User user =
                userRepository.save(
                        User.builder()
                                .app(app)
                                .tenant(tenant)
                                .email("deleted-user-" + UUID.randomUUID() + "@example.com")
                                .passwordHash("hash")
                                .firstName("Deleted")
                                .lastName("User")
                                .status(UserStatus.ACTIVE)
                                .build());

        String token =
                accessTokenIssuer
                        .issueForUser(
                                user, app, tenant, client, Collections.singletonList("TENANT_USER"))
                        .tokenValue();

        // Delete user from database
        userRepository.delete(user);

        mockMvc.perform(get("/api/v1/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.CONTENT_TYPE, "application/problem+json"))
                .andExpect(jsonPath("$.code").value("unauthorized"));
    }
}
