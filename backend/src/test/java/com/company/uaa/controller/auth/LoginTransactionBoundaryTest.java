package com.company.uaa.controller.auth;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.uaa.dto.auth.AppLoginRequest;
import com.company.uaa.dto.platform.PlatformLoginRequest;
import com.company.uaa.model.entity.App;
import com.company.uaa.model.entity.AppManager;
import com.company.uaa.model.entity.Client;
import com.company.uaa.model.entity.Tenant;
import com.company.uaa.model.entity.User;
import com.company.uaa.model.enums.AppManagerStatus;
import com.company.uaa.model.enums.UserStatus;
import com.company.uaa.repository.AppManagerRepository;
import com.company.uaa.repository.ClientRepository;
import com.company.uaa.repository.RefreshTokenRepository;
import com.company.uaa.repository.TenantRepository;
import com.company.uaa.repository.UserRepository;
import com.company.uaa.service.PasswordService;
import com.company.uaa.service.app.AppProvisioningService;
import com.company.uaa.service.tenant.TenantProvisioningService;
import com.company.uaa.support.IntegrationTest;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@IntegrationTest
@AutoConfigureMockMvc
class LoginTransactionBoundaryTest {

    @Autowired private MockMvc mockMvc;

    @Autowired private ObjectMapper objectMapper;

    @Autowired private AppManagerRepository appManagerRepository;

    @Autowired private UserRepository userRepository;

    @Autowired private ClientRepository clientRepository;

    @Autowired private TenantRepository tenantRepository;

    @Autowired private RefreshTokenRepository refreshTokenRepository;

    @Autowired private AppProvisioningService appProvisioningService;

    @Autowired private TenantProvisioningService tenantProvisioningService;

    @MockitoSpyBean private PasswordService passwordService;

    @Test
    @DisplayName("1. Platform password is verified outside transaction")
    void platformPasswordIsVerifiedOutsideTransaction() throws Exception {
        String email = "mgr-tx-" + UUID.randomUUID() + "@example.com";
        String password = "ManagerPass123!";

        appManagerRepository.save(
                AppManager.builder()
                        .email(email)
                        .firstName("Mgr")
                        .lastName("Tx")
                        .passwordHash(passwordService.hash(password))
                        .status(AppManagerStatus.ACTIVE)
                        .build());

        List<Boolean> txActiveList = new ArrayList<>();
        doAnswer(
                        invocation -> {
                            txActiveList.add(
                                    TransactionSynchronizationManager.isActualTransactionActive());
                            return invocation.callRealMethod();
                        })
                .when(passwordService)
                .matchesOrDummy(anyString(), any());

        PlatformLoginRequest req =
                PlatformLoginRequest.builder().email(email).password(password).build();

        mockMvc.perform(
                        post("/platform/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk());

        assertFalse(txActiveList.isEmpty());
        for (Boolean txActive : txActiveList) {
            assertFalse(txActive, "Expected password verification to occur outside transaction");
        }
    }

    @Test
    @DisplayName("2. App password is verified outside transaction")
    void appPasswordIsVerifiedOutsideTransaction() throws Exception {
        String mgrEmail = "mgr-apptx-" + UUID.randomUUID() + "@example.com";
        AppManager manager =
                appManagerRepository.save(
                        AppManager.builder()
                                .email(mgrEmail)
                                .firstName("Mgr")
                                .lastName("AppTx")
                                .passwordHash(passwordService.hash("ManagerPass123!"))
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        String slug = "tx-app-" + UUID.randomUUID().toString().substring(0, 8);
        App app = appProvisioningService.createApp(manager.getId(), "Tx App", slug);
        Tenant tenant =
                tenantProvisioningService.createTenant(
                        app.getId(), "default", "Default Tenant", false);
        Client client =
                clientRepository.save(
                        Client.builder()
                                .app(app)
                                .clientId(
                                        "pub-client-"
                                                + UUID.randomUUID().toString().substring(0, 8))
                                .name("Public Client")
                                .clientType(com.company.uaa.model.enums.ClientType.PUBLIC)
                                .status(com.company.uaa.model.enums.ClientStatus.ACTIVE)
                                .allowedOrigins(List.of("https://example.com"))
                                .build());

        String userEmail = "user-tx-" + UUID.randomUUID() + "@example.com";
        String userPassword = "UserPass123!";
        userRepository.save(
                User.builder()
                        .app(app)
                        .tenant(tenant)
                        .email(userEmail)
                        .passwordHash(passwordService.hash(userPassword))
                        .status(UserStatus.ACTIVE)
                        .build());

        List<Boolean> txActiveList = new ArrayList<>();
        doAnswer(
                        invocation -> {
                            txActiveList.add(
                                    TransactionSynchronizationManager.isActualTransactionActive());
                            return invocation.callRealMethod();
                        })
                .when(passwordService)
                .matchesOrDummy(anyString(), any());

        AppLoginRequest req =
                AppLoginRequest.builder()
                        .clientId(client.getClientId())
                        .email(userEmail)
                        .password(userPassword)
                        .build();

        mockMvc.perform(
                        post("/{appSlug}/auth/login", slug)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk());

        assertFalse(txActiveList.isEmpty());
        for (Boolean txActive : txActiveList) {
            assertFalse(txActive, "Expected password verification to occur outside transaction");
        }
    }

    @Test
    @DisplayName("3. Platform login fails when password changes during verification")
    void platformLoginFailsWhenPasswordChangesDuringVerification() throws Exception {
        String email = "mgr-race-" + UUID.randomUUID() + "@example.com";
        String password = "ManagerPass123!";

        AppManager manager =
                appManagerRepository.save(
                        AppManager.builder()
                                .email(email)
                                .firstName("Mgr")
                                .lastName("Race")
                                .passwordHash(passwordService.hash(password))
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        doAnswer(
                        invocation -> {
                            Boolean matches = (Boolean) invocation.callRealMethod();
                            if (Boolean.TRUE.equals(matches)) {
                                AppManager current =
                                        appManagerRepository
                                                .findById(manager.getId())
                                                .orElseThrow();
                                current.setPasswordHash(
                                        passwordService.hash("NewDifferentPassword123!"));
                                appManagerRepository.saveAndFlush(current);
                            }
                            return matches;
                        })
                .when(passwordService)
                .matchesOrDummy(anyString(), any());

        PlatformLoginRequest req =
                PlatformLoginRequest.builder().email(email).password(password).build();

        mockMvc.perform(
                        post("/platform/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("invalid_credentials"));

        boolean tokenExists =
                refreshTokenRepository.findAll().stream()
                        .anyMatch(
                                rt ->
                                        rt.getAppManager() != null
                                                && manager.getId()
                                                        .equals(rt.getAppManager().getId()));
        assertFalse(
                tokenExists,
                "No refresh tokens should be issued when verification hash mismatches");
    }

    @Test
    @DisplayName("4. App login fails when password changes during verification")
    void appLoginFailsWhenPasswordChangesDuringVerification() throws Exception {
        String mgrEmail = "mgr-apprace-" + UUID.randomUUID() + "@example.com";
        AppManager manager =
                appManagerRepository.save(
                        AppManager.builder()
                                .email(mgrEmail)
                                .firstName("Mgr")
                                .lastName("AppRace")
                                .passwordHash(passwordService.hash("ManagerPass123!"))
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        String slug = "race-app-" + UUID.randomUUID().toString().substring(0, 8);
        App app = appProvisioningService.createApp(manager.getId(), "Race App", slug);
        Tenant tenant =
                tenantProvisioningService.createTenant(
                        app.getId(), "default", "Default Tenant", false);
        Client client =
                clientRepository.save(
                        Client.builder()
                                .app(app)
                                .clientId(
                                        "pub-client-"
                                                + UUID.randomUUID().toString().substring(0, 8))
                                .name("Public Client")
                                .clientType(com.company.uaa.model.enums.ClientType.PUBLIC)
                                .status(com.company.uaa.model.enums.ClientStatus.ACTIVE)
                                .allowedOrigins(List.of("https://example.com"))
                                .build());

        String userEmail = "user-race-" + UUID.randomUUID() + "@example.com";
        String userPassword = "UserPass123!";
        User user =
                userRepository.save(
                        User.builder()
                                .app(app)
                                .tenant(tenant)
                                .email(userEmail)
                                .passwordHash(passwordService.hash(userPassword))
                                .status(UserStatus.ACTIVE)
                                .build());

        doAnswer(
                        invocation -> {
                            Boolean matches = (Boolean) invocation.callRealMethod();
                            if (Boolean.TRUE.equals(matches)) {
                                User current = userRepository.findById(user.getId()).orElseThrow();
                                current.setPasswordHash(
                                        passwordService.hash("NewUserDifferentPassword123!"));
                                userRepository.saveAndFlush(current);
                            }
                            return matches;
                        })
                .when(passwordService)
                .matchesOrDummy(anyString(), any());

        AppLoginRequest req =
                AppLoginRequest.builder()
                        .clientId(client.getClientId())
                        .email(userEmail)
                        .password(userPassword)
                        .build();

        mockMvc.perform(
                        post("/{appSlug}/auth/login", slug)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("invalid_credentials"));

        boolean tokenExists =
                refreshTokenRepository.findAll().stream()
                        .anyMatch(
                                rt ->
                                        rt.getUser() != null
                                                && user.getId().equals(rt.getUser().getId()));
        assertFalse(
                tokenExists,
                "No refresh tokens should be issued when verification hash mismatches");
    }
}
