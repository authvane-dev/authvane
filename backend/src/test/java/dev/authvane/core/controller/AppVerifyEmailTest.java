package dev.authvane.core.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.authvane.core.dto.AppRegisterRequest;
import dev.authvane.core.dto.PasswordGrantRequest;
import dev.authvane.core.dto.VerifyEmailRequest;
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
import dev.authvane.core.repository.ClientRepository;
import dev.authvane.core.repository.TenantRepository;
import dev.authvane.core.repository.UserRepository;
import dev.authvane.core.service.AppProvisioningService;
import dev.authvane.core.service.MailMessage;
import dev.authvane.core.service.MailService;
import dev.authvane.core.service.PasswordService;
import dev.authvane.core.service.TenantProvisioningService;
import dev.authvane.core.support.IntegrationTest;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
@AutoConfigureMockMvc
class AppVerifyEmailTest {

    @Autowired private MockMvc mockMvc;

    @Autowired private ObjectMapper objectMapper;

    @Autowired private AppManagerRepository appManagerRepository;

    @Autowired private ClientRepository clientRepository;

    @Autowired private TenantRepository tenantRepository;

    @Autowired private UserRepository userRepository;

    @Autowired private AppProvisioningService appProvisioningService;

    @Autowired private TenantProvisioningService tenantProvisioningService;

    @Autowired private PasswordService passwordService;

    @MockitoBean private MailService mailSender;

    private App appA;
    private Tenant tenantA;
    private Client clientA;

    private App appB;
    private Tenant tenantB;

    @BeforeEach
    void setUp() {
        clearInvocations(mailSender);

        AppManager manager =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("mgr-" + UUID.randomUUID() + "@example.com")
                                .firstName("App")
                                .lastName("Manager")
                                .passwordHash(passwordService.hash("ManagerPass123!"))
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        String slugA = "verify-a-" + UUID.randomUUID().toString().substring(0, 8);
        appA = appProvisioningService.createApp(manager.getId(), "Verify App A", slugA);
        tenantA =
                tenantProvisioningService.createTenant(
                        appA.getId(), "default", "Default Tenant", false);
        tenantA.setSelfRegistrationEnabled(true);
        tenantA = tenantRepository.save(tenantA);

        clientA =
                clientRepository.save(
                        Client.builder()
                                .app(appA)
                                .clientId(
                                        "pub-client-a-"
                                                + UUID.randomUUID().toString().substring(0, 8))
                                .name("Public Client A")
                                .clientType(ClientType.PUBLIC)
                                .status(ClientStatus.ACTIVE)
                                .build());

        String slugB = "verify-b-" + UUID.randomUUID().toString().substring(0, 8);
        appB = appProvisioningService.createApp(manager.getId(), "Verify App B", slugB);
        tenantB =
                tenantProvisioningService.createTenant(
                        appB.getId(), "default", "Default Tenant", false);
    }

    private String extractTokenFromMail(MailMessage message) {
        String actionUrl = (String) message.variables().get("actionUrl");
        assertNotNull(actionUrl);
        return actionUrl.substring(actionUrl.indexOf("#token=") + 7);
    }

    @Test
    @DisplayName("User can verify email and successfully log in")
    void testVerifyEmailAndLogin() throws Exception {
        String email = "verify-ok-" + UUID.randomUUID() + "@example.com";
        AppRegisterRequest regReq =
                AppRegisterRequest.builder()
                        .clientId(clientA.getClientId())
                        .tenantSlug(tenantA.getSlug())
                        .email(email)
                        .password("Password123!")
                        .firstName("Valid")
                        .lastName("User")
                        .build();

        mockMvc.perform(
                        post("/v1/{appSlug}/auth/register", appA.getSlug())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(regReq)))
                .andExpect(status().isAccepted());

        ArgumentCaptor<MailMessage> captor = ArgumentCaptor.forClass(MailMessage.class);
        verify(mailSender).send(captor.capture());
        String token = extractTokenFromMail(captor.getValue());

        // Verify email
        VerifyEmailRequest verifyReq = new VerifyEmailRequest(token);
        mockMvc.perform(
                        post("/v1/{appSlug}/auth/verify-email", appA.getSlug())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(verifyReq)))
                .andExpect(status().isNoContent());

        User user = userRepository.findByAppIdAndEmail(appA.getId(), email).orElseThrow();
        assertEquals(UserStatus.ACTIVE, user.getStatus());
        assertNotNull(user.getEmailVerifiedAt());

        // Login succeeds
        PasswordGrantRequest loginReq =
                new PasswordGrantRequest(clientA.getClientId(), email, "Password123!");

        mockMvc.perform(
                        post("/v1/{appSlug}/auth/token", appA.getSlug())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(loginReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty());
    }

    @Test
    @DisplayName("Verification token cannot be used twice")
    void testTokenCannotBeUsedTwice() throws Exception {
        String email = "twice-" + UUID.randomUUID() + "@example.com";
        AppRegisterRequest regReq =
                AppRegisterRequest.builder()
                        .clientId(clientA.getClientId())
                        .tenantSlug(tenantA.getSlug())
                        .email(email)
                        .password("Password123!")
                        .build();

        mockMvc.perform(
                        post("/v1/{appSlug}/auth/register", appA.getSlug())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(regReq)))
                .andExpect(status().isAccepted());

        ArgumentCaptor<MailMessage> captor = ArgumentCaptor.forClass(MailMessage.class);
        verify(mailSender).send(captor.capture());
        String token = extractTokenFromMail(captor.getValue());

        VerifyEmailRequest verifyReq = new VerifyEmailRequest(token);

        // First verification succeeds
        mockMvc.perform(
                        post("/v1/{appSlug}/auth/verify-email", appA.getSlug())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(verifyReq)))
                .andExpect(status().isNoContent());

        // Second verification fails with 400 invalid_token
        mockMvc.perform(
                        post("/v1/{appSlug}/auth/verify-email", appA.getSlug())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(verifyReq)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_token"));
    }

    @Test
    @DisplayName("Token of App A is rejected at App B")
    void testTokenRejectedAtDifferentApp() throws Exception {
        String email = "diff-app-" + UUID.randomUUID() + "@example.com";
        AppRegisterRequest regReq =
                AppRegisterRequest.builder()
                        .clientId(clientA.getClientId())
                        .tenantSlug(tenantA.getSlug())
                        .email(email)
                        .password("Password123!")
                        .build();

        mockMvc.perform(
                        post("/v1/{appSlug}/auth/register", appA.getSlug())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(regReq)))
                .andExpect(status().isAccepted());

        ArgumentCaptor<MailMessage> captor = ArgumentCaptor.forClass(MailMessage.class);
        verify(mailSender).send(captor.capture());
        String token = extractTokenFromMail(captor.getValue());

        VerifyEmailRequest verifyReq = new VerifyEmailRequest(token);

        // Try to verify token on appB
        mockMvc.perform(
                        post("/v1/{appSlug}/auth/verify-email", appB.getSlug())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(verifyReq)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_token"));
    }

    @Test
    @DisplayName("Disabled user verifying email retains DISABLED status")
    void testDisabledUserRetainsDisabledStatus() throws Exception {
        String email = "disabled-ver-" + UUID.randomUUID() + "@example.com";
        AppRegisterRequest regReq =
                AppRegisterRequest.builder()
                        .clientId(clientA.getClientId())
                        .tenantSlug(tenantA.getSlug())
                        .email(email)
                        .password("Password123!")
                        .build();

        mockMvc.perform(
                        post("/v1/{appSlug}/auth/register", appA.getSlug())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(regReq)))
                .andExpect(status().isAccepted());

        ArgumentCaptor<MailMessage> captor = ArgumentCaptor.forClass(MailMessage.class);
        verify(mailSender).send(captor.capture());
        String token = extractTokenFromMail(captor.getValue());

        // Admin disables user before user verifies
        User user = userRepository.findByAppIdAndEmail(appA.getId(), email).orElseThrow();
        user.setStatus(UserStatus.DISABLED);
        userRepository.save(user);

        // Verification call
        VerifyEmailRequest verifyReq = new VerifyEmailRequest(token);
        mockMvc.perform(
                        post("/v1/{appSlug}/auth/verify-email", appA.getSlug())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(verifyReq)))
                .andExpect(status().isNoContent());

        User refreshed = userRepository.findByAppIdAndEmail(appA.getId(), email).orElseThrow();
        assertEquals(UserStatus.DISABLED, refreshed.getStatus());
        assertNotNull(refreshed.getEmailVerifiedAt());

        // Login fails because account is disabled
        PasswordGrantRequest loginReq =
                new PasswordGrantRequest(clientA.getClientId(), email, "Password123!");

        mockMvc.perform(
                        post("/v1/{appSlug}/auth/token", appA.getSlug())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(loginReq)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("account_disabled"));
    }
}
