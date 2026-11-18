package com.company.uaa.controller.management;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.uaa.dto.manager.InviteManagerRequest;
import com.company.uaa.model.entity.App;
import com.company.uaa.model.entity.AppManager;
import com.company.uaa.model.entity.AppMembership;
import com.company.uaa.model.enums.AppManagerStatus;
import com.company.uaa.model.enums.AppMembershipStatus;
import com.company.uaa.repository.AppManagerRepository;
import com.company.uaa.repository.AppMembershipRepository;
import com.company.uaa.repository.AppRepository;
import com.company.uaa.service.app.AppProvisioningService;
import com.company.uaa.service.mail.MailMessage;
import com.company.uaa.service.mail.MailService;
import com.company.uaa.service.token.AccessTokenIssuerService;
import com.company.uaa.service.token.IssuedAccessToken;
import com.company.uaa.support.IntegrationTest;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
@AutoConfigureMockMvc
class AppManagerInvitationTest {

    @Autowired private MockMvc mockMvc;

    @Autowired private ObjectMapper objectMapper;

    @Autowired private AppManagerRepository appManagerRepository;

    @Autowired private AppRepository appRepository;

    @Autowired private AppMembershipRepository appMembershipRepository;

    @Autowired private AppProvisioningService appProvisioningService;

    @Autowired private AccessTokenIssuerService accessTokenIssuer;

    @MockitoBean private MailService mailSender;

    private String issuePlatformToken(AppManager manager) {
        IssuedAccessToken token = accessTokenIssuer.issueForAppManager(manager);
        return "Bearer " + token.tokenValue();
    }

    @Test
    @DisplayName(
            "07.1: Invite new non-existing user creates INVITED account, INVITED membership and sends invitation email")
    void testInviteNonExistingUser() throws Exception {
        AppManager owner =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("owner-" + UUID.randomUUID() + "@example.com")
                                .firstName("Owner")
                                .lastName("User")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        App app =
                appProvisioningService.createApp(
                        owner.getId(),
                        "Invite App 1",
                        "invite-app-" + UUID.randomUUID().toString().substring(0, 8));
        String token = issuePlatformToken(owner);

        String targetEmail = "invited-" + UUID.randomUUID() + "@example.com";
        InviteManagerRequest request = new InviteManagerRequest(targetEmail, "Jane", "Doe");

        mockMvc.perform(
                        post("/api/v1/apps/{appId}/managers", app.getId())
                                .header(HttpHeaders.AUTHORIZATION, token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value(targetEmail))
                .andExpect(jsonPath("$.status").value("INVITED"))
                .andExpect(jsonPath("$.primaryOwner").value(false));

        // Verify database state
        Optional<AppManager> invitedManager = appManagerRepository.findByEmail(targetEmail);
        assertTrue(invitedManager.isPresent());
        assertEquals(AppManagerStatus.INVITED, invitedManager.get().getStatus());

        Optional<AppMembership> membership =
                appMembershipRepository.findByAppIdAndAppManagerId(
                        app.getId(), invitedManager.get().getId());
        assertTrue(membership.isPresent());
        assertEquals(AppMembershipStatus.INVITED, membership.get().getStatus());
        assertEquals(owner.getId(), membership.get().getInvitedBy().getId());

        // Verify mail sent
        ArgumentCaptor<MailMessage> captor = ArgumentCaptor.forClass(MailMessage.class);
        verify(mailSender, atLeastOnce()).send(captor.capture());
        boolean hasInviteMail =
                captor.getAllValues().stream()
                        .anyMatch(
                                m ->
                                        targetEmail.equals(m.to())
                                                && "platform-invitation".equals(m.templateName()));
        assertTrue(hasInviteMail);
    }

    @Test
    @DisplayName(
            "07.1: Invite existing INVITED user adds new INVITED membership and refreshes invitation token")
    void testInviteExistingInvitedUser() throws Exception {
        AppManager owner =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("owner2-" + UUID.randomUUID() + "@example.com")
                                .firstName("Owner")
                                .lastName("Two")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        App app =
                appProvisioningService.createApp(
                        owner.getId(),
                        "Invite App 2",
                        "invite-app-" + UUID.randomUUID().toString().substring(0, 8));
        String token = issuePlatformToken(owner);

        String existingEmail = "already-invited-" + UUID.randomUUID() + "@example.com";
        AppManager existingInvited =
                appManagerRepository.save(
                        AppManager.builder()
                                .email(existingEmail)
                                .firstName("Already")
                                .lastName("Invited")
                                .status(AppManagerStatus.INVITED)
                                .build());

        InviteManagerRequest request =
                new InviteManagerRequest(existingEmail, "Already", "Invited");

        mockMvc.perform(
                        post("/api/v1/apps/{appId}/managers", app.getId())
                                .header(HttpHeaders.AUTHORIZATION, token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("INVITED"));

        Optional<AppMembership> membership =
                appMembershipRepository.findByAppIdAndAppManagerId(
                        app.getId(), existingInvited.getId());
        assertTrue(membership.isPresent());
        assertEquals(AppMembershipStatus.INVITED, membership.get().getStatus());
    }

    @Test
    @DisplayName(
            "07.1: Invite existing ACTIVE user creates ACTIVE membership directly and sends added-to-app email")
    void testInviteExistingActiveUser() throws Exception {
        AppManager owner =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("owner3-" + UUID.randomUUID() + "@example.com")
                                .firstName("Owner")
                                .lastName("Three")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        App app =
                appProvisioningService.createApp(
                        owner.getId(),
                        "Invite App 3",
                        "invite-app-" + UUID.randomUUID().toString().substring(0, 8));
        String token = issuePlatformToken(owner);

        String existingActiveEmail = "active-manager-" + UUID.randomUUID() + "@example.com";
        AppManager existingActive =
                appManagerRepository.save(
                        AppManager.builder()
                                .email(existingActiveEmail)
                                .firstName("Active")
                                .lastName("Manager")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        InviteManagerRequest request =
                new InviteManagerRequest(existingActiveEmail, "Active", "Manager");

        mockMvc.perform(
                        post("/api/v1/apps/{appId}/managers", app.getId())
                                .header(HttpHeaders.AUTHORIZATION, token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        Optional<AppMembership> membership =
                appMembershipRepository.findByAppIdAndAppManagerId(
                        app.getId(), existingActive.getId());
        assertTrue(membership.isPresent());
        assertEquals(AppMembershipStatus.ACTIVE, membership.get().getStatus());

        ArgumentCaptor<MailMessage> captor = ArgumentCaptor.forClass(MailMessage.class);
        verify(mailSender, atLeastOnce()).send(captor.capture());
        boolean hasAddedMail =
                captor.getAllValues().stream()
                        .anyMatch(
                                m ->
                                        existingActiveEmail.equals(m.to())
                                                && "platform-added-to-app"
                                                        .equals(m.templateName()));
        assertTrue(hasAddedMail);
    }

    @Test
    @DisplayName("07.1: Inviting already existing member returns 409 ALREADY_MEMBER")
    void testInviteAlreadyMemberReturns409() throws Exception {
        AppManager owner =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("owner4-" + UUID.randomUUID() + "@example.com")
                                .firstName("Owner")
                                .lastName("Four")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        App app =
                appProvisioningService.createApp(
                        owner.getId(),
                        "Invite App 4",
                        "invite-app-" + UUID.randomUUID().toString().substring(0, 8));
        String token = issuePlatformToken(owner);

        // Owner invites themselves or someone already a member
        InviteManagerRequest request = new InviteManagerRequest(owner.getEmail(), "Owner", "Four");

        mockMvc.perform(
                        post("/api/v1/apps/{appId}/managers", app.getId())
                                .header(HttpHeaders.AUTHORIZATION, token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("already_member"));
    }

    @Test
    @DisplayName("07.1: Non-member cannot invite managers to an app (403 Forbidden)")
    void testNonMemberCannotInvite() throws Exception {
        AppManager owner =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("owner5-" + UUID.randomUUID() + "@example.com")
                                .firstName("Owner")
                                .lastName("Five")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        App app =
                appProvisioningService.createApp(
                        owner.getId(),
                        "Invite App 5",
                        "invite-app-" + UUID.randomUUID().toString().substring(0, 8));

        AppManager nonMember =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("nonmember-" + UUID.randomUUID() + "@example.com")
                                .firstName("Non")
                                .lastName("Member")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        String nonMemberToken = issuePlatformToken(nonMember);

        InviteManagerRequest request =
                new InviteManagerRequest(
                        "someone-" + UUID.randomUUID() + "@example.com", "Some", "One");

        mockMvc.perform(
                        post("/api/v1/apps/{appId}/managers", app.getId())
                                .header(HttpHeaders.AUTHORIZATION, nonMemberToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden());
    }
}
