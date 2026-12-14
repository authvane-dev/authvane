package dev.authvane.core.controller;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.authvane.core.config.AuthvaneProperties;
import dev.authvane.core.dto.AppForgotPasswordRequest;
import dev.authvane.core.dto.AppRegisterRequest;
import dev.authvane.core.dto.PasswordGrantRequest;
import dev.authvane.core.model.App;
import dev.authvane.core.model.AppManager;
import dev.authvane.core.model.AppManagerStatus;
import dev.authvane.core.model.Client;
import dev.authvane.core.model.ClientStatus;
import dev.authvane.core.model.ClientType;
import dev.authvane.core.model.Tenant;
import dev.authvane.core.model.User;
import dev.authvane.core.model.UserStatus;
import dev.authvane.core.repository.AppManagerRepository;
import dev.authvane.core.repository.AppRepository;
import dev.authvane.core.repository.ClientRepository;
import dev.authvane.core.repository.UserRepository;
import dev.authvane.core.service.AppProvisioningService;
import dev.authvane.core.service.ConsoleClients;
import dev.authvane.core.service.KeyEncryptionService;
import dev.authvane.core.service.PasswordService;
import dev.authvane.core.service.TenantProvisioningService;
import dev.authvane.core.service.TurnstileVerifier;
import dev.authvane.core.service.impl.TurnstileGuardServiceImpl;
import dev.authvane.core.support.IntegrationTest;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
@AutoConfigureMockMvc
class AppTurnstileTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private AppManagerRepository appManagerRepository;
    @Autowired private AppRepository appRepository;
    @Autowired private ClientRepository clientRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private AppProvisioningService appProvisioningService;
    @Autowired private TenantProvisioningService tenantProvisioningService;
    @Autowired private KeyEncryptionService keyEncryptionService;
    @Autowired private PasswordService passwordService;
    @Autowired private AuthvaneProperties authvaneProperties;

    @MockitoBean private TurnstileVerifier turnstileVerifier;

    private App app;
    private Tenant tenant;
    private Client customClient;
    private User user;

    @BeforeEach
    void setUp() {
        authvaneProperties.getTurnstile().setSecretKey("inst-secret");
        authvaneProperties.getTurnstile().setFailOpen(false);
        reset(turnstileVerifier);

        AppManager manager =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("mgr-" + UUID.randomUUID() + "@example.com")
                                .firstName("App")
                                .lastName("Manager")
                                .passwordHash(passwordService.hash("ManagerPass123!"))
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        String slug = "app-ts-" + UUID.randomUUID().toString().substring(0, 8);
        app = appProvisioningService.createApp(manager.getId(), "TS App", slug);
        tenant = tenantProvisioningService.createTenant(app.getId(), "default", "Default", true);
        customClient =
                clientRepository.save(
                        Client.builder()
                                .app(app)
                                .clientId("pub-" + UUID.randomUUID().toString().substring(0, 8))
                                .name("Custom Public")
                                .clientType(ClientType.PUBLIC)
                                .status(ClientStatus.ACTIVE)
                                .allowedOrigins(List.of("https://example.com"))
                                .build());
        user =
                userRepository.save(
                        User.builder()
                                .app(app)
                                .tenant(tenant)
                                .email("u-" + UUID.randomUUID() + "@example.com")
                                .passwordHash(passwordService.hash("UserPass123!"))
                                .status(UserStatus.ACTIVE)
                                .build());
    }

    @AfterEach
    void tearDown() {
        authvaneProperties.getTurnstile().setSecretKey("");
        authvaneProperties.getTurnstile().setFailOpen(false);
    }

    @Test
    @DisplayName("Console client uses instance secret; custom client skips when app has no keys")
    void consoleClientEnforcedCustomClientSkippedWithoutAppKeys() throws Exception {
        // Console client without token -> 400 turnstile_failed
        PasswordGrantRequest consoleReq =
                new PasswordGrantRequest(
                        ConsoleClients.forApp(app.getSlug()), user.getEmail(), "UserPass123!");
        mockMvc.perform(
                        post("/v1/{appSlug}/auth/token", app.getSlug())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(consoleReq)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("turnstile_failed"));

        // Custom client without token -> 200 OK (app has no Turnstile keys)
        PasswordGrantRequest customReq =
                new PasswordGrantRequest(
                        customClient.getClientId(), user.getEmail(), "UserPass123!");
        mockMvc.perform(
                        post("/v1/{appSlug}/auth/token", app.getSlug())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(customReq)))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName(
            "App keys protect custom client on login, register, and forgot-password; console client cannot bypass app keys when instance secret is empty")
    void appKeysEnforcedAndBypassBlocked() throws Exception {
        app.setTurnstileSiteKey("app-site-key");
        app.setTurnstileSecretKeyEncrypted(
                keyEncryptionService.encrypt(
                        "app-secret-key".getBytes(StandardCharsets.UTF_8),
                        TurnstileGuardServiceImpl.associatedDataForApp(app.getId())));
        appRepository.saveAndFlush(app);

        // Custom client missing token on register -> 400 turnstile_failed
        AppRegisterRequest regReq =
                AppRegisterRequest.builder()
                        .clientId(customClient.getClientId())
                        .tenantSlug(tenant.getSlug())
                        .email("new-" + UUID.randomUUID() + "@example.com")
                        .password("UserPass123!")
                        .build();
        mockMvc.perform(
                        post("/v1/{appSlug}/auth/register", app.getSlug())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(regReq)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("turnstile_failed"));

        // Custom client missing token on forgot-password -> 400 turnstile_failed
        AppForgotPasswordRequest forgotReq =
                AppForgotPasswordRequest.builder()
                        .clientId(customClient.getClientId())
                        .email(user.getEmail())
                        .build();
        mockMvc.perform(
                        post("/v1/{appSlug}/auth/password/forgot", app.getSlug())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(forgotReq)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("turnstile_failed"));

        // Custom client with valid app-key token -> 200 OK
        when(turnstileVerifier.verify(eq("app-secret-key"), eq("valid-app-tok"), any()))
                .thenReturn(TurnstileVerifier.VerificationResult.of(true, null, List.of()));
        PasswordGrantRequest customValid =
                new PasswordGrantRequest(
                        customClient.getClientId(),
                        user.getEmail(),
                        "UserPass123!",
                        "valid-app-tok");
        mockMvc.perform(
                        post("/v1/{appSlug}/auth/token", app.getSlug())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(customValid)))
                .andExpect(status().isOk());

        // DB-level edge case: instance secret empty, caller names console client -> still enforces
        // app secret!
        authvaneProperties.getTurnstile().setSecretKey("");
        PasswordGrantRequest bypassAttempt =
                new PasswordGrantRequest(
                        ConsoleClients.forApp(app.getSlug()), user.getEmail(), "UserPass123!");
        mockMvc.perform(
                        post("/v1/{appSlug}/auth/token", app.getSlug())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(bypassAttempt)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("turnstile_failed"));
    }
}
