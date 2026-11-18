package com.company.uaa.controller.auth;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.uaa.dto.auth.AppLoginRequest;
import com.company.uaa.dto.common.AcceptInvitationRequest;
import com.company.uaa.model.entity.App;
import com.company.uaa.model.entity.AppManager;
import com.company.uaa.model.entity.Client;
import com.company.uaa.model.entity.Tenant;
import com.company.uaa.model.entity.User;
import com.company.uaa.model.enums.AppManagerStatus;
import com.company.uaa.model.enums.ClientStatus;
import com.company.uaa.model.enums.ClientType;
import com.company.uaa.model.enums.UserStatus;
import com.company.uaa.repository.AppManagerRepository;
import com.company.uaa.repository.AuditEventRepository;
import com.company.uaa.repository.ClientRepository;
import com.company.uaa.repository.UserRepository;
import com.company.uaa.service.PasswordService;
import com.company.uaa.service.app.AppProvisioningService;
import com.company.uaa.service.mail.MailMessage;
import com.company.uaa.service.mail.MailService;
import com.company.uaa.service.tenant.TenantProvisioningService;
import com.company.uaa.service.user.UserInvitationService;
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
class AppInvitationAcceptTest {

    @Autowired private MockMvc mockMvc;

    @Autowired private ObjectMapper objectMapper;

    @Autowired private AppManagerRepository appManagerRepository;

    @Autowired private ClientRepository clientRepository;

    @Autowired private UserRepository userRepository;

    @Autowired private AppProvisioningService appProvisioningService;

    @Autowired private TenantProvisioningService tenantProvisioningService;

    @Autowired private UserInvitationService userInvitationService;

    @Autowired private PasswordService passwordService;

    @Autowired private AuditEventRepository auditEventRepository;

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

        String slugA = "invite-a-" + UUID.randomUUID().toString().substring(0, 8);
        appA = appProvisioningService.createApp(manager.getId(), "Invite App A", slugA);
        tenantA =
                tenantProvisioningService.createTenant(
                        appA.getId(), "default", "Default Tenant", false);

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

        String slugB = "invite-b-" + UUID.randomUUID().toString().substring(0, 8);
        appB = appProvisioningService.createApp(manager.getId(), "Invite App B", slugB);
        tenantB =
                tenantProvisioningService.createTenant(
                        appB.getId(), "default", "Default Tenant", false);
    }

    private String extractTokenFromMail(MailMessage message) {
        String invitationUrl = (String) message.variables().get("invitationUrl");
        assertNotNull(invitationUrl);
        return invitationUrl.substring(invitationUrl.indexOf("#token=") + 7);
    }

    @Test
    @DisplayName("Invited user can accept invitation and successfully log in")
    void testAcceptInvitationAndLogin() throws Exception {
        String email = "invited-" + UUID.randomUUID() + "@example.com";
        User user =
                userInvitationService.inviteNewUser(
                        appA.getId(), tenantA.getId(), email, "Invited", "User", List.of());

        assertEquals(UserStatus.INVITED, user.getStatus());

        ArgumentCaptor<MailMessage> captor = ArgumentCaptor.forClass(MailMessage.class);
        verify(mailSender).send(captor.capture());
        String token = extractTokenFromMail(captor.getValue());

        String chosenPassword = "SecurePass123!456";
        AcceptInvitationRequest acceptReq =
                new AcceptInvitationRequest(
                        token, chosenPassword, "CompletedFirst", "CompletedLast");

        mockMvc.perform(
                        post("/" + appA.getSlug() + "/auth/invitation/accept")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(acceptReq)))
                .andExpect(status().isNoContent());

        User updatedUser = userRepository.findById(user.getId()).orElseThrow();
        assertEquals(UserStatus.ACTIVE, updatedUser.getStatus());
        assertEquals("CompletedFirst", updatedUser.getFirstName());
        assertEquals("CompletedLast", updatedUser.getLastName());
        assertNotNull(updatedUser.getEmailVerifiedAt());

        // Now user can log in
        mockMvc.perform(
                        post("/" + appA.getSlug() + "/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                AppLoginRequest.builder()
                                                        .clientId(clientA.getClientId())
                                                        .email(email)
                                                        .password(chosenPassword)
                                                        .build())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty());
    }

    @Test
    @DisplayName("App A invitation token is rejected at App B invitation endpoint")
    void testCrossAppInvitationRejected() throws Exception {
        String email = "invited-cross-" + UUID.randomUUID() + "@example.com";
        userInvitationService.inviteNewUser(
                appA.getId(), tenantA.getId(), email, "Cross", "User", List.of());

        ArgumentCaptor<MailMessage> captor = ArgumentCaptor.forClass(MailMessage.class);
        verify(mailSender).send(captor.capture());
        String token = extractTokenFromMail(captor.getValue());

        AcceptInvitationRequest acceptReq =
                new AcceptInvitationRequest(token, "SecurePass123!456", "First", "Last");

        mockMvc.perform(
                        post("/" + appB.getSlug() + "/auth/invitation/accept")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(acceptReq)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_token"));
    }

    @Test
    @DisplayName("Resending invitation invalidates earlier token")
    void testResendInvitationInvalidatesOldToken() throws Exception {
        String email = "resend-" + UUID.randomUUID() + "@example.com";
        User user =
                userInvitationService.inviteNewUser(
                        appA.getId(), tenantA.getId(), email, "Resend", "User", List.of());

        ArgumentCaptor<MailMessage> captor1 = ArgumentCaptor.forClass(MailMessage.class);
        verify(mailSender).send(captor1.capture());
        String token1 = extractTokenFromMail(captor1.getValue());

        clearInvocations(mailSender);

        // Resend invitation
        userInvitationService.resendInvitation(user.getId());

        ArgumentCaptor<MailMessage> captor2 = ArgumentCaptor.forClass(MailMessage.class);
        verify(mailSender).send(captor2.capture());
        String token2 = extractTokenFromMail(captor2.getValue());

        assertNotEquals(token1, token2);

        // First token is now invalidated
        AcceptInvitationRequest oldReq =
                new AcceptInvitationRequest(token1, "SecurePass123!456", "First", "Last");

        mockMvc.perform(
                        post("/" + appA.getSlug() + "/auth/invitation/accept")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(oldReq)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_token"));

        // Second token succeeds
        AcceptInvitationRequest newReq =
                new AcceptInvitationRequest(token2, "SecurePass123!456", "First", "Last");

        mockMvc.perform(
                        post("/" + appA.getSlug() + "/auth/invitation/accept")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(newReq)))
                .andExpect(status().isNoContent());
    }

    @Test
    @DisplayName("Active user cannot accept invitation (400 invalid_token)")
    void activeUserCannotAcceptInvitation() throws Exception {
        String email = "active-reject-" + UUID.randomUUID() + "@example.com";
        User user =
                userInvitationService.inviteNewUser(
                        appA.getId(), tenantA.getId(), email, "Active", "User", List.of());

        ArgumentCaptor<MailMessage> captor = ArgumentCaptor.forClass(MailMessage.class);
        verify(mailSender).send(captor.capture());
        String token = extractTokenFromMail(captor.getValue());

        // Make user ACTIVE manually
        String originalHash = user.getPasswordHash();
        user.setStatus(UserStatus.ACTIVE);
        userRepository.save(user);

        AcceptInvitationRequest acceptReq =
                new AcceptInvitationRequest(token, "NewPassword123!456", "Active", "User");

        mockMvc.perform(
                        post("/" + appA.getSlug() + "/auth/invitation/accept")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(acceptReq)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_token"));

        User reloadedUser = userRepository.findById(user.getId()).orElseThrow();
        assertEquals(originalHash, reloadedUser.getPasswordHash());
    }

    @Test
    @DisplayName("Accepting invitation writes USER_INVITATION_ACCEPTED audit event")
    void acceptingInvitationWritesAuditEvent() throws Exception {
        String email = "audit-invite-" + UUID.randomUUID() + "@example.com";
        User user =
                userInvitationService.inviteNewUser(
                        appA.getId(), tenantA.getId(), email, "Audit", "User", List.of());

        ArgumentCaptor<MailMessage> captor = ArgumentCaptor.forClass(MailMessage.class);
        verify(mailSender).send(captor.capture());
        String token = extractTokenFromMail(captor.getValue());

        AcceptInvitationRequest acceptReq =
                new AcceptInvitationRequest(token, "SecurePass123!456", "Audit", "User");

        mockMvc.perform(
                        post("/" + appA.getSlug() + "/auth/invitation/accept")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(acceptReq)))
                .andExpect(status().isNoContent());

        List<com.company.uaa.model.entity.AuditEvent> events = auditEventRepository.findAll();
        boolean found =
                events.stream()
                        .anyMatch(
                                e ->
                                        com.company.uaa.model.enums.AuditEventType
                                                        .USER_INVITATION_ACCEPTED
                                                        .name()
                                                        .equals(e.getEventType())
                                                && user.getId().equals(e.getTargetId()));
        assertTrue(found, "Expected USER_INVITATION_ACCEPTED audit event for user");
    }
}
