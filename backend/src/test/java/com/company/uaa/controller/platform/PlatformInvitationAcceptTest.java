package com.company.uaa.controller.platform;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.uaa.dto.common.AcceptInvitationRequest;
import com.company.uaa.dto.platform.PlatformLoginRequest;
import com.company.uaa.model.entity.App;
import com.company.uaa.model.entity.AppManager;
import com.company.uaa.model.entity.AppMembership;
import com.company.uaa.model.enums.AppManagerStatus;
import com.company.uaa.model.enums.AppMembershipStatus;
import com.company.uaa.model.enums.VerificationTokenType;
import com.company.uaa.repository.AppManagerRepository;
import com.company.uaa.repository.AppMembershipRepository;
import com.company.uaa.service.app.AppProvisioningService;
import com.company.uaa.service.token.VerificationOwner;
import com.company.uaa.service.token.VerificationTokenService;
import com.company.uaa.support.IntegrationTest;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
@AutoConfigureMockMvc
class PlatformInvitationAcceptTest {

    @Autowired private MockMvc mockMvc;

    @Autowired private ObjectMapper objectMapper;

    @Autowired private AppManagerRepository appManagerRepository;

    @Autowired private AppMembershipRepository appMembershipRepository;

    @Autowired private AppProvisioningService appProvisioningService;

    @Autowired private VerificationTokenService verificationTokenService;

    @Autowired private JdbcTemplate jdbcTemplate;

    @Autowired private com.company.uaa.service.ratelimit.RateLimiterService rateLimiter;

    @org.junit.jupiter.api.BeforeEach
    void setUp() {
        rateLimiter.reset();
    }

    @Test
    @DisplayName(
            "07.2: Accepting invitation activates account, hashes password, and enables login and app access")
    void testAcceptInvitationSuccessfully() throws Exception {
        AppManager owner =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("owner-" + UUID.randomUUID() + "@example.com")
                                .firstName("Owner")
                                .lastName("One")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        App app =
                appProvisioningService.createApp(
                        owner.getId(),
                        "Accept App",
                        "accept-app-" + UUID.randomUUID().toString().substring(0, 8));

        String managerEmail = "invited-accept-" + UUID.randomUUID() + "@example.com";
        AppManager manager =
                appManagerRepository.save(
                        AppManager.builder()
                                .email(managerEmail)
                                .firstName("Invited")
                                .lastName("Person")
                                .status(AppManagerStatus.INVITED)
                                .build());

        AppMembership membership =
                appMembershipRepository.save(
                        AppMembership.builder()
                                .app(app)
                                .appManager(manager)
                                .status(AppMembershipStatus.INVITED)
                                .primaryOwner(false)
                                .invitedBy(owner)
                                .build());

        String rawToken =
                verificationTokenService.issue(
                        VerificationTokenType.INVITATION,
                        new VerificationOwner.AppManagerOwner(manager.getId()));

        AcceptInvitationRequest acceptReq =
                new AcceptInvitationRequest(
                        rawToken, "StrongNewPassword123!", "Activated", "Manager");

        mockMvc.perform(
                        post("/platform/auth/invitation/accept")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(acceptReq)))
                .andExpect(status().isNoContent());

        // Verify manager is ACTIVE and updated
        AppManager updatedManager = appManagerRepository.findById(manager.getId()).orElseThrow();
        assertEquals(AppManagerStatus.ACTIVE, updatedManager.getStatus());
        assertEquals("Activated", updatedManager.getFirstName());
        assertEquals("Manager", updatedManager.getLastName());
        assertNotNull(updatedManager.getEmailVerifiedAt());

        // Verify membership is ACTIVE
        AppMembership updatedMembership =
                appMembershipRepository.findById(membership.getId()).orElseThrow();
        assertEquals(AppMembershipStatus.ACTIVE, updatedMembership.getStatus());

        // Verify manager can now log in
        PlatformLoginRequest loginReq =
                new PlatformLoginRequest(managerEmail, "StrongNewPassword123!");
        String loginResponse =
                mockMvc.perform(
                                post("/platform/auth/login")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(objectMapper.writeValueAsString(loginReq)))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.accessToken").isNotEmpty())
                        .andReturn()
                        .getResponse()
                        .getContentAsString();

        String accessToken = objectMapper.readTree(loginResponse).get("accessToken").asText();

        // Verify manager sees the app in listApps
        mockMvc.perform(
                        get("/api/v1/apps")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + app.getId() + "')]").isNotEmpty());
    }

    @Test
    @DisplayName("07.2: Expired invitation token (>72h) cannot be accepted (400 INVALID_TOKEN)")
    void testExpiredInvitationTokenRejected() throws Exception {
        AppManager manager =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("expired-inv-" + UUID.randomUUID() + "@example.com")
                                .firstName("Expired")
                                .lastName("Invitee")
                                .status(AppManagerStatus.INVITED)
                                .build());

        String rawToken =
                verificationTokenService.issue(
                        VerificationTokenType.INVITATION,
                        new VerificationOwner.AppManagerOwner(manager.getId()));

        // Manually adjust token expiration in DB to 1 hour ago
        jdbcTemplate.update(
                "UPDATE verification_tokens SET expires_at = ?",
                Timestamp.from(Instant.now().minus(1, ChronoUnit.HOURS)));

        AcceptInvitationRequest acceptReq =
                new AcceptInvitationRequest(
                        rawToken, "StrongNewPassword123!", "Expired", "Invitee");

        mockMvc.perform(
                        post("/platform/auth/invitation/accept")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(acceptReq)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_token"));
    }

    @Test
    @DisplayName(
            "07.2: Accepting invitation activates multiple pending memberships for the same manager")
    void testAcceptingActivatesAllPendingMemberships() throws Exception {
        AppManager owner1 =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("ownerA-" + UUID.randomUUID() + "@example.com")
                                .firstName("Owner")
                                .lastName("A")
                                .status(AppManagerStatus.ACTIVE)
                                .build());
        App app1 =
                appProvisioningService.createApp(
                        owner1.getId(),
                        "Multi App 1",
                        "multi-app-" + UUID.randomUUID().toString().substring(0, 8));

        AppManager owner2 =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("ownerB-" + UUID.randomUUID() + "@example.com")
                                .firstName("Owner")
                                .lastName("B")
                                .status(AppManagerStatus.ACTIVE)
                                .build());
        App app2 =
                appProvisioningService.createApp(
                        owner2.getId(),
                        "Multi App 2",
                        "multi-app-" + UUID.randomUUID().toString().substring(0, 8));

        String managerEmail = "multi-invite-" + UUID.randomUUID() + "@example.com";
        AppManager multiManager =
                appManagerRepository.save(
                        AppManager.builder()
                                .email(managerEmail)
                                .firstName("Multi")
                                .lastName("Invite")
                                .status(AppManagerStatus.INVITED)
                                .build());

        // Invited to app 1
        AppMembership mem1 =
                appMembershipRepository.save(
                        AppMembership.builder()
                                .app(app1)
                                .appManager(multiManager)
                                .status(AppMembershipStatus.INVITED)
                                .primaryOwner(false)
                                .build());

        // Also invited to app 2
        AppMembership mem2 =
                appMembershipRepository.save(
                        AppMembership.builder()
                                .app(app2)
                                .appManager(multiManager)
                                .status(AppMembershipStatus.INVITED)
                                .primaryOwner(false)
                                .build());

        // Issue token
        String rawToken =
                verificationTokenService.issue(
                        VerificationTokenType.INVITATION,
                        new VerificationOwner.AppManagerOwner(multiManager.getId()));

        AcceptInvitationRequest acceptReq =
                new AcceptInvitationRequest(
                        rawToken, "StrongNewPassword123!", "Multi", "Activated");

        mockMvc.perform(
                        post("/platform/auth/invitation/accept")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(acceptReq)))
                .andExpect(status().isNoContent());

        // Both memberships must now be ACTIVE
        assertEquals(
                AppMembershipStatus.ACTIVE,
                appMembershipRepository.findById(mem1.getId()).orElseThrow().getStatus());
        assertEquals(
                AppMembershipStatus.ACTIVE,
                appMembershipRepository.findById(mem2.getId()).orElseThrow().getStatus());
    }

    @Test
    @DisplayName("Disabled manager cannot accept invitation (400 invalid_token)")
    void disabledManagerCannotAcceptInvitation() throws Exception {
        AppManager owner =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("owner-dis-" + UUID.randomUUID() + "@example.com")
                                .firstName("Owner")
                                .lastName("Dis")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        App app =
                appProvisioningService.createApp(
                        owner.getId(),
                        "Dis App",
                        "dis-app-" + UUID.randomUUID().toString().substring(0, 8));

        String managerEmail = "disabled-mgr-" + UUID.randomUUID() + "@example.com";
        AppManager manager =
                appManagerRepository.save(
                        AppManager.builder()
                                .email(managerEmail)
                                .firstName("Disabled")
                                .lastName("Manager")
                                .status(AppManagerStatus.INVITED)
                                .build());

        appMembershipRepository.save(
                AppMembership.builder()
                        .app(app)
                        .appManager(manager)
                        .status(AppMembershipStatus.INVITED)
                        .primaryOwner(false)
                        .build());

        String rawToken =
                verificationTokenService.issue(
                        VerificationTokenType.INVITATION,
                        new VerificationOwner.AppManagerOwner(manager.getId()));

        // Mark manager as DISABLED
        manager.setStatus(AppManagerStatus.DISABLED);
        appManagerRepository.save(manager);

        AcceptInvitationRequest acceptReq =
                new AcceptInvitationRequest(
                        rawToken, "StrongNewPassword123!", "Disabled", "Manager");

        mockMvc.perform(
                        post("/platform/auth/invitation/accept")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(acceptReq)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_token"));

        AppManager reloaded = appManagerRepository.findById(manager.getId()).orElseThrow();
        assertEquals(AppManagerStatus.DISABLED, reloaded.getStatus());
    }

    @Test
    @DisplayName(
            "Active manager acceptance only activates memberships and does not change password")
    void activeManagerAcceptanceOnlyActivatesMemberships() throws Exception {
        String existingPasswordHash = "$argon2id$v=19$m=16384,t=2,p=1$fakeexistinghash";
        AppManager owner =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("owner-act-" + UUID.randomUUID() + "@example.com")
                                .firstName("Owner")
                                .lastName("Act")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        App app =
                appProvisioningService.createApp(
                        owner.getId(),
                        "Act App",
                        "act-app-" + UUID.randomUUID().toString().substring(0, 8));

        String managerEmail = "active-mgr-" + UUID.randomUUID() + "@example.com";
        AppManager manager =
                appManagerRepository.save(
                        AppManager.builder()
                                .email(managerEmail)
                                .firstName("Active")
                                .lastName("Manager")
                                .passwordHash(existingPasswordHash)
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        AppMembership membership =
                appMembershipRepository.save(
                        AppMembership.builder()
                                .app(app)
                                .appManager(manager)
                                .status(AppMembershipStatus.INVITED)
                                .primaryOwner(false)
                                .build());

        String rawToken =
                verificationTokenService.issue(
                        VerificationTokenType.INVITATION,
                        new VerificationOwner.AppManagerOwner(manager.getId()));

        AcceptInvitationRequest acceptReq =
                new AcceptInvitationRequest(
                        rawToken, "BrandNewPassword123!", "DifferentFirst", "DifferentLast");

        mockMvc.perform(
                        post("/platform/auth/invitation/accept")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(acceptReq)))
                .andExpect(status().isNoContent());

        AppManager reloaded = appManagerRepository.findById(manager.getId()).orElseThrow();
        assertEquals(existingPasswordHash, reloaded.getPasswordHash());
        assertEquals("Active", reloaded.getFirstName());
        assertEquals("Manager", reloaded.getLastName());

        AppMembership reloadedMembership =
                appMembershipRepository.findById(membership.getId()).orElseThrow();
        assertEquals(AppMembershipStatus.ACTIVE, reloadedMembership.getStatus());
    }
}
