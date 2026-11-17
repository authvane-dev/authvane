package com.company.uaa.controller.auth;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.uaa.dto.auth.AppLoginRequest;
import com.company.uaa.dto.auth.AppRegisterRequest;
import com.company.uaa.model.entity.App;
import com.company.uaa.model.entity.AppManager;
import com.company.uaa.model.entity.Client;
import com.company.uaa.model.entity.Role;
import com.company.uaa.model.entity.Tenant;
import com.company.uaa.model.entity.User;
import com.company.uaa.model.enums.AppManagerStatus;
import com.company.uaa.model.enums.ClientStatus;
import com.company.uaa.model.enums.ClientType;
import com.company.uaa.model.enums.TenantStatus;
import com.company.uaa.model.enums.UserStatus;
import com.company.uaa.repository.AppManagerRepository;
import com.company.uaa.repository.ClientRepository;
import com.company.uaa.repository.RoleRepository;
import com.company.uaa.repository.TenantRepository;
import com.company.uaa.repository.UserRepository;
import com.company.uaa.repository.UserRoleRepository;
import com.company.uaa.service.PasswordService;
import com.company.uaa.service.app.AppProvisioningService;
import com.company.uaa.service.mail.MailMessage;
import com.company.uaa.service.mail.MailService;
import com.company.uaa.service.tenant.TenantProvisioningService;
import com.company.uaa.support.IntegrationTest;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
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
class AppRegistrationTest {

    @Autowired private MockMvc mockMvc;

    @Autowired private ObjectMapper objectMapper;

    @Autowired private AppManagerRepository appManagerRepository;

    @Autowired private ClientRepository clientRepository;

    @Autowired private TenantRepository tenantRepository;

    @Autowired private RoleRepository roleRepository;

    @Autowired private UserRepository userRepository;

    @Autowired private UserRoleRepository userRoleRepository;

    @Autowired private AppProvisioningService appProvisioningService;

    @Autowired private TenantProvisioningService tenantProvisioningService;

    @Autowired private PasswordService passwordService;

    @Autowired private com.company.uaa.service.ratelimit.RateLimiterService rateLimiter;

    @MockitoBean private MailService mailSender;

    private App appA;
    private Tenant tenantA;
    private Role defaultRoleA;
    private Client clientA;

    private App appB;
    private Tenant tenantB;
    private Client clientB;

    @BeforeEach
    void setUp() {
        rateLimiter.reset();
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

        String slugA = "reg-a-" + UUID.randomUUID().toString().substring(0, 8);
        appA = appProvisioningService.createApp(manager.getId(), "Reg App A", slugA);
        tenantA =
                tenantProvisioningService.createTenant(appA.getId(), "acme", "Acme Tenant", false);

        // Create a default role for tenant A
        defaultRoleA =
                roleRepository.save(
                        Role.builder()
                                .app(appA)
                                .tenant(tenantA)
                                .name("MEMBER")
                                .description("Default Member Role")
                                .builtIn(false)
                                .build());

        tenantA.setSelfRegistrationEnabled(true);
        tenantA.setDefaultRole(defaultRoleA);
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

        String slugB = "reg-b-" + UUID.randomUUID().toString().substring(0, 8);
        appB = appProvisioningService.createApp(manager.getId(), "Reg App B", slugB);
        tenantB =
                tenantProvisioningService.createTenant(appB.getId(), "beta", "Beta Tenant", false);
        tenantB.setSelfRegistrationEnabled(true);
        tenantB = tenantRepository.save(tenantB);

        clientB =
                clientRepository.save(
                        Client.builder()
                                .app(appB)
                                .clientId(
                                        "pub-client-b-"
                                                + UUID.randomUUID().toString().substring(0, 8))
                                .name("Public Client B")
                                .clientType(ClientType.PUBLIC)
                                .status(ClientStatus.ACTIVE)
                                .build());
    }

    @Test
    @DisplayName(
            "New user registers with email; user, default role, and verification email are created")
    void testRegisterNewUserWithDefaultRole() throws Exception {
        String email = "alice-" + UUID.randomUUID() + "@example.com";
        AppRegisterRequest req =
                AppRegisterRequest.builder()
                        .clientId(clientA.getClientId())
                        .tenantSlug(tenantA.getSlug())
                        .email(email)
                        .password("Password123!")
                        .firstName("Alice")
                        .lastName("Smith")
                        .build();

        mockMvc.perform(
                        post("/{appSlug}/auth/register", appA.getSlug())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isAccepted());

        User user = userRepository.findByAppIdAndEmail(appA.getId(), email).orElseThrow();
        assertEquals(UserStatus.PENDING_VERIFICATION, user.getStatus());
        assertEquals("Alice", user.getFirstName());
        assertEquals("Smith", user.getLastName());
        assertEquals(tenantA.getId(), user.getTenant().getId());

        List<String> roleNames = userRoleRepository.findRoleNamesByUserId(user.getId());
        assertTrue(roleNames.contains("MEMBER"));

        ArgumentCaptor<MailMessage> captor = ArgumentCaptor.forClass(MailMessage.class);
        verify(mailSender).send(captor.capture());
        MailMessage message = captor.getValue();
        assertEquals(email, message.to());
        assertEquals("app-verify-email.html", message.templateName());
        assertTrue(message.variables().containsKey("actionUrl"));
    }

    @Test
    @DisplayName("When tenant has no default role, user is created without roles")
    void testRegisterNewUserWithoutDefaultRole() throws Exception {
        tenantA.setDefaultRole(null);
        tenantRepository.save(tenantA);

        String email = "norole-" + UUID.randomUUID() + "@example.com";
        AppRegisterRequest req =
                AppRegisterRequest.builder()
                        .clientId(clientA.getClientId())
                        .tenantSlug(tenantA.getSlug())
                        .email(email)
                        .password("Password123!")
                        .firstName("No")
                        .lastName("Role")
                        .build();

        mockMvc.perform(
                        post("/{appSlug}/auth/register", appA.getSlug())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isAccepted());

        User user = userRepository.findByAppIdAndEmail(appA.getId(), email).orElseThrow();
        assertEquals(UserStatus.PENDING_VERIFICATION, user.getStatus());

        List<String> roleNames = userRoleRepository.findRoleNamesByUserId(user.getId());
        assertTrue(roleNames.isEmpty());
    }

    @Test
    @DisplayName(
            "Registering with existing email returns 202 without creating user and sends account-exists email")
    void testRegisterExistingEmail() throws Exception {
        String email = "existing-" + UUID.randomUUID() + "@example.com";
        AppRegisterRequest req =
                AppRegisterRequest.builder()
                        .clientId(clientA.getClientId())
                        .tenantSlug(tenantA.getSlug())
                        .email(email)
                        .password("Password123!")
                        .firstName("First")
                        .lastName("User")
                        .build();

        // First registration
        mockMvc.perform(
                        post("/{appSlug}/auth/register", appA.getSlug())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isAccepted());

        clearInvocations(mailSender);

        // Second registration with same email
        AppRegisterRequest req2 =
                AppRegisterRequest.builder()
                        .clientId(clientA.getClientId())
                        .tenantSlug(tenantA.getSlug())
                        .email(email)
                        .password("DifferentPass123!")
                        .firstName("Second")
                        .lastName("User")
                        .build();

        mockMvc.perform(
                        post("/{appSlug}/auth/register", appA.getSlug())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(req2)))
                .andExpect(status().isAccepted());

        // Exactly one user with this email
        assertEquals(
                1,
                userRepository.findAll().stream()
                        .filter(
                                u ->
                                        u.getApp().getId().equals(appA.getId())
                                                && u.getEmail().equalsIgnoreCase(email))
                        .count());

        ArgumentCaptor<MailMessage> captor = ArgumentCaptor.forClass(MailMessage.class);
        verify(mailSender).send(captor.capture());
        MailMessage message = captor.getValue();
        assertEquals(email, message.to());
        assertEquals("app-account-exists.html", message.templateName());
        assertTrue(message.variables().containsKey("loginUrl"));
        assertTrue(message.variables().containsKey("resetPasswordUrl"));
        assertTrue(
                String.valueOf(message.variables().get("resetPasswordUrl"))
                        .endsWith("/forgot-password"));
    }

    @Test
    @DisplayName("Same email can register in a different app")
    void testRegisterSameEmailDifferentApp() throws Exception {
        String email = "multi-" + UUID.randomUUID() + "@example.com";

        AppRegisterRequest reqA =
                AppRegisterRequest.builder()
                        .clientId(clientA.getClientId())
                        .tenantSlug(tenantA.getSlug())
                        .email(email)
                        .password("Password123!")
                        .build();

        mockMvc.perform(
                        post("/{appSlug}/auth/register", appA.getSlug())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(reqA)))
                .andExpect(status().isAccepted());

        AppRegisterRequest reqB =
                AppRegisterRequest.builder()
                        .clientId(clientB.getClientId())
                        .tenantSlug(tenantB.getSlug())
                        .email(email)
                        .password("Password123!")
                        .build();

        mockMvc.perform(
                        post("/{appSlug}/auth/register", appB.getSlug())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(reqB)))
                .andExpect(status().isAccepted());

        assertTrue(userRepository.findByAppIdAndEmail(appA.getId(), email).isPresent());
        assertTrue(userRepository.findByAppIdAndEmail(appB.getId(), email).isPresent());
    }

    @Test
    @DisplayName("Registration returns 403 if self-registration is disabled or tenant is inactive")
    void testSelfRegistrationDisabledOrInactive() throws Exception {
        // Disabled self registration
        tenantA.setSelfRegistrationEnabled(false);
        tenantRepository.save(tenantA);

        AppRegisterRequest req =
                AppRegisterRequest.builder()
                        .clientId(clientA.getClientId())
                        .tenantSlug(tenantA.getSlug())
                        .email("disabled-" + UUID.randomUUID() + "@example.com")
                        .password("Password123!")
                        .build();

        mockMvc.perform(
                        post("/{appSlug}/auth/register", appA.getSlug())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("self_registration_disabled"));

        // Inactive tenant
        tenantA.setSelfRegistrationEnabled(true);
        tenantA.setStatus(TenantStatus.INACTIVE);
        tenantRepository.save(tenantA);

        mockMvc.perform(
                        post("/{appSlug}/auth/register", appA.getSlug())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("self_registration_disabled"));
    }

    @Test
    @DisplayName("Login by unverified user returns account_not_verified")
    void testUnverifiedUserLoginReturnsError() throws Exception {
        String email = "unverified-" + UUID.randomUUID() + "@example.com";
        AppRegisterRequest req =
                AppRegisterRequest.builder()
                        .clientId(clientA.getClientId())
                        .tenantSlug(tenantA.getSlug())
                        .email(email)
                        .password("Password123!")
                        .build();

        mockMvc.perform(
                        post("/{appSlug}/auth/register", appA.getSlug())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isAccepted());

        AppLoginRequest loginReq =
                AppLoginRequest.builder()
                        .clientId(clientA.getClientId())
                        .email(email)
                        .password("Password123!")
                        .build();

        mockMvc.perform(
                        post("/{appSlug}/auth/login", appA.getSlug())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(loginReq)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("account_not_verified"));
    }

    @Test
    @DisplayName("Registration rate limit is applied per IP")
    void testRateLimitApplies() throws Exception {
        String uniqueIp = "198.51.100." + (int) (Math.random() * 200 + 10);

        for (int i = 0; i < 5; i++) {
            AppRegisterRequest req =
                    AppRegisterRequest.builder()
                            .clientId(clientA.getClientId())
                            .tenantSlug(tenantA.getSlug())
                            .email("ratelimit-" + i + "-" + UUID.randomUUID() + "@example.com")
                            .password("Password123!")
                            .build();

            mockMvc.perform(
                            post("/{appSlug}/auth/register", appA.getSlug())
                                    .header("X-Forwarded-For", uniqueIp)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(objectMapper.writeValueAsString(req)))
                    .andExpect(status().isAccepted());
        }

        // 6th attempt should be rate limited
        AppRegisterRequest excessReq =
                AppRegisterRequest.builder()
                        .clientId(clientA.getClientId())
                        .tenantSlug(tenantA.getSlug())
                        .email("ratelimit-excess-" + UUID.randomUUID() + "@example.com")
                        .password("Password123!")
                        .build();

        mockMvc.perform(
                        post("/{appSlug}/auth/register", appA.getSlug())
                                .header("X-Forwarded-For", uniqueIp)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(excessReq)))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("rate_limited"));
    }

    @Test
    @DisplayName("Registration rejects 11-character password with 400 validation_failed")
    void registerRejectsElevenCharacterPassword() throws Exception {
        AppRegisterRequest req =
                AppRegisterRequest.builder()
                        .clientId(clientA.getClientId())
                        .tenantSlug(tenantA.getSlug())
                        .email("eleven-chars-" + UUID.randomUUID() + "@example.com")
                        .password("ShortPass1!") // 11 characters
                        .build();

        mockMvc.perform(
                        post("/{appSlug}/auth/register", appA.getSlug())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_failed"));
    }
}
