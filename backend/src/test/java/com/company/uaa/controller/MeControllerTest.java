package com.company.uaa.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.uaa.model.App;
import com.company.uaa.model.AppManager;
import com.company.uaa.model.AppManagerStatus;
import com.company.uaa.model.AppStatus;
import com.company.uaa.model.Client;
import com.company.uaa.model.ClientStatus;
import com.company.uaa.model.ClientType;
import com.company.uaa.model.Tenant;
import com.company.uaa.model.TenantStatus;
import com.company.uaa.model.User;
import com.company.uaa.model.UserStatus;
import com.company.uaa.repository.AppManagerRepository;
import com.company.uaa.repository.AppRepository;
import com.company.uaa.repository.ClientRepository;
import com.company.uaa.repository.TenantRepository;
import com.company.uaa.repository.UserRepository;
import com.company.uaa.service.AccessTokenIssuerService;
import com.company.uaa.service.SigningKeyService;
import com.company.uaa.support.IntegrationTest;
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
