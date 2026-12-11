package com.authvane.core.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.authvane.core.model.App;
import com.authvane.core.model.AppManager;
import com.authvane.core.model.AppManagerStatus;
import com.authvane.core.model.Client;
import com.authvane.core.model.ClientStatus;
import com.authvane.core.model.ClientType;
import com.authvane.core.model.Tenant;
import com.authvane.core.model.User;
import com.authvane.core.model.UserStatus;
import com.authvane.core.repository.AppManagerRepository;
import com.authvane.core.repository.ClientRepository;
import com.authvane.core.repository.UserRepository;
import com.authvane.core.service.AccessTokenIssuerService;
import com.authvane.core.service.AppProvisioningService;
import com.authvane.core.service.TenantProvisioningService;
import com.authvane.core.support.IntegrationTest;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
@AutoConfigureMockMvc
class AccountSecurityChainTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private AppManagerRepository appManagerRepository;
    @Autowired private AppProvisioningService appProvisioningService;
    @Autowired private TenantProvisioningService tenantProvisioningService;
    @Autowired private ClientRepository clientRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private AccessTokenIssuerService accessTokenIssuerService;

    @Test
    void acceptsActiveAppClientTokensAndRejectsPlatformOtherAppAndDisabledClients()
            throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        AppManager manager =
                appManagerRepository.saveAndFlush(
                        AppManager.builder()
                                .email("acct-sec-" + suffix + "@example.com")
                                .firstName("Acct")
                                .lastName("Sec")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        App appA = appProvisioningService.createApp(manager.getId(), "App A", "acct-a-" + suffix);
        App appB = appProvisioningService.createApp(manager.getId(), "App B", "acct-b-" + suffix);
        Tenant tenantA =
                tenantProvisioningService.createTenant(
                        appA.getId(), "ta-" + suffix, "Tenant A", false);
        Tenant tenantB =
                tenantProvisioningService.createTenant(
                        appB.getId(), "tb-" + suffix, "Tenant B", false);

        User userA =
                userRepository.saveAndFlush(
                        User.builder()
                                .app(appA)
                                .tenant(tenantA)
                                .email("user-a-" + suffix + "@example.com")
                                .status(UserStatus.ACTIVE)
                                .build());
        User userB =
                userRepository.saveAndFlush(
                        User.builder()
                                .app(appB)
                                .tenant(tenantB)
                                .email("user-b-" + suffix + "@example.com")
                                .status(UserStatus.ACTIVE)
                                .build());

        Client consoleClientA =
                clientRepository
                        .findByAppIdAndClientId(appA.getId(), "console_" + appA.getSlug())
                        .orElseThrow();
        Client publicClientA =
                clientRepository.saveAndFlush(
                        Client.builder()
                                .app(appA)
                                .clientId("web_" + suffix)
                                .name("Web App")
                                .clientType(ClientType.PUBLIC)
                                .status(ClientStatus.ACTIVE)
                                .build());
        Client disabledClientA =
                clientRepository.saveAndFlush(
                        Client.builder()
                                .app(appA)
                                .clientId("dis_" + suffix)
                                .name("Disabled App")
                                .clientType(ClientType.PUBLIC)
                                .status(ClientStatus.INACTIVE)
                                .build());
        Client consoleClientB =
                clientRepository
                        .findByAppIdAndClientId(appB.getId(), "console_" + appB.getSlug())
                        .orElseThrow();

        String consoleTokenA =
                accessTokenIssuerService
                        .issueForUser(userA, appA, tenantA, consoleClientA, List.of())
                        .tokenValue();
        String publicTokenA =
                accessTokenIssuerService
                        .issueForUser(userA, appA, tenantA, publicClientA, List.of())
                        .tokenValue();
        String disabledClientTokenA =
                accessTokenIssuerService
                        .issueForUser(userA, appA, tenantA, disabledClientA, List.of())
                        .tokenValue();
        String otherAppTokenB =
                accessTokenIssuerService
                        .issueForUser(userB, appB, tenantB, consoleClientB, List.of())
                        .tokenValue();
        String platformToken = accessTokenIssuerService.issueForAppManager(manager).tokenValue();

        String endpoint = "/v1/" + appA.getSlug() + "/account/mfa";

        // Console client token accepted
        mockMvc.perform(get(endpoint).header(HttpHeaders.AUTHORIZATION, "Bearer " + consoleTokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false));

        // Any active public client of the app accepted
        mockMvc.perform(get(endpoint).header(HttpHeaders.AUTHORIZATION, "Bearer " + publicTokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false));

        // Platform token rejected with 401
        mockMvc.perform(get(endpoint).header(HttpHeaders.AUTHORIZATION, "Bearer " + platformToken))
                .andExpect(status().isUnauthorized());

        // Other app token rejected with 401
        mockMvc.perform(get(endpoint).header(HttpHeaders.AUTHORIZATION, "Bearer " + otherAppTokenB))
                .andExpect(status().isUnauthorized());

        // Disabled client token rejected with 401
        mockMvc.perform(
                        get(endpoint)
                                .header(
                                        HttpHeaders.AUTHORIZATION,
                                        "Bearer " + disabledClientTokenA))
                .andExpect(status().isUnauthorized());

        // Missing token rejected with 401
        mockMvc.perform(get(endpoint)).andExpect(status().isUnauthorized());
    }
}
