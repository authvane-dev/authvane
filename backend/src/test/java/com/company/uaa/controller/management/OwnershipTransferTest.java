package com.company.uaa.controller.management;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.uaa.model.entity.App;
import com.company.uaa.model.entity.AppManager;
import com.company.uaa.model.entity.AppMembership;
import com.company.uaa.model.enums.AppManagerStatus;
import com.company.uaa.model.enums.AppMembershipStatus;
import com.company.uaa.repository.AppManagerRepository;
import com.company.uaa.repository.AppMembershipRepository;
import com.company.uaa.service.app.AppProvisioningService;
import com.company.uaa.service.mail.MailMessage;
import com.company.uaa.service.mail.MailService;
import com.company.uaa.service.token.AccessTokenIssuerService;
import com.company.uaa.service.token.IssuedAccessToken;
import com.company.uaa.support.IntegrationTest;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
@AutoConfigureMockMvc
class OwnershipTransferTest {

    @Autowired private MockMvc mockMvc;

    @Autowired private AppManagerRepository appManagerRepository;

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
            "07.4: Primary Owner transfers ownership to active member; new owner can then manage app and old owner can leave")
    void testTransferOwnershipSuccess() throws Exception {
        AppManager oldOwner =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("old-owner-" + UUID.randomUUID() + "@example.com")
                                .firstName("Old")
                                .lastName("Owner")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        App app =
                appProvisioningService.createApp(
                        oldOwner.getId(),
                        "Transfer App 1",
                        "tr-app-" + UUID.randomUUID().toString().substring(0, 8));

        AppManager newOwner =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("new-owner-" + UUID.randomUUID() + "@example.com")
                                .firstName("New")
                                .lastName("Owner")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        AppMembership newOwnerMem =
                appMembershipRepository.save(
                        AppMembership.builder()
                                .app(app)
                                .appManager(newOwner)
                                .status(AppMembershipStatus.ACTIVE)
                                .primaryOwner(false)
                                .build());

        String oldOwnerToken = issuePlatformToken(oldOwner);

        // Transfer ownership to newOwner
        mockMvc.perform(
                        post(
                                        "/api/v1/apps/{appId}/managers/{managerId}/transfer-ownership",
                                        app.getId(),
                                        newOwner.getId())
                                .header(HttpHeaders.AUTHORIZATION, oldOwnerToken))
                .andExpect(status().isNoContent());

        // Verify in DB
        AppMembership updatedOldOwnerMem =
                appMembershipRepository
                        .findByAppIdAndAppManagerId(app.getId(), oldOwner.getId())
                        .orElseThrow();
        assertFalse(updatedOldOwnerMem.isPrimaryOwner());

        AppMembership updatedNewOwnerMem =
                appMembershipRepository
                        .findByAppIdAndAppManagerId(app.getId(), newOwner.getId())
                        .orElseThrow();
        assertTrue(updatedNewOwnerMem.isPrimaryOwner());

        // Old owner can now remove themselves / leave
        mockMvc.perform(
                        delete(
                                        "/api/v1/apps/{appId}/managers/{managerId}",
                                        app.getId(),
                                        oldOwner.getId())
                                .header(HttpHeaders.AUTHORIZATION, oldOwnerToken))
                .andExpect(status().isNoContent());

        assertTrue(
                appMembershipRepository
                        .findByAppIdAndAppManagerId(app.getId(), oldOwner.getId())
                        .isEmpty());

        // Verify mail sent to new owner
        ArgumentCaptor<MailMessage> captor = ArgumentCaptor.forClass(MailMessage.class);
        verify(mailSender, atLeastOnce()).send(captor.capture());
        boolean hasTransferMail =
                captor.getAllValues().stream()
                        .anyMatch(
                                m ->
                                        newOwner.getEmail().equals(m.to())
                                                && "platform-ownership-transferred"
                                                        .equals(m.templateName()));
        assertTrue(hasTransferMail);
    }

    @Test
    @DisplayName(
            "07.4: Cannot transfer ownership to an INVITED member (409 INVALID_OWNERSHIP_TARGET)")
    void testCannotTransferToInvitedMember() throws Exception {
        AppManager owner =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("owner-invtarget-" + UUID.randomUUID() + "@example.com")
                                .firstName("Owner")
                                .lastName("Target")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        App app =
                appProvisioningService.createApp(
                        owner.getId(),
                        "Transfer App 2",
                        "tr-app-" + UUID.randomUUID().toString().substring(0, 8));

        AppManager invitedMember =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("invited-target-" + UUID.randomUUID() + "@example.com")
                                .firstName("Invited")
                                .lastName("Target")
                                .status(AppManagerStatus.INVITED)
                                .build());

        appMembershipRepository.save(
                AppMembership.builder()
                        .app(app)
                        .appManager(invitedMember)
                        .status(AppMembershipStatus.INVITED)
                        .primaryOwner(false)
                        .build());

        String ownerToken = issuePlatformToken(owner);

        mockMvc.perform(
                        post(
                                        "/api/v1/apps/{appId}/managers/{managerId}/transfer-ownership",
                                        app.getId(),
                                        invitedMember.getId())
                                .header(HttpHeaders.AUTHORIZATION, ownerToken))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("invalid_ownership_target"));
    }

    @Test
    @DisplayName("07.4: Non-Primary Owner cannot transfer ownership (403 Forbidden)")
    void testNonOwnerCannotTransferOwnership() throws Exception {
        AppManager owner =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("owner-notallowed-" + UUID.randomUUID() + "@example.com")
                                .firstName("Owner")
                                .lastName("NotAllowed")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        App app =
                appProvisioningService.createApp(
                        owner.getId(),
                        "Transfer App 3",
                        "tr-app-" + UUID.randomUUID().toString().substring(0, 8));

        AppManager memberA =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("memberA-notallowed-" + UUID.randomUUID() + "@example.com")
                                .firstName("Member")
                                .lastName("A")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        AppManager memberB =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("memberB-notallowed-" + UUID.randomUUID() + "@example.com")
                                .firstName("Member")
                                .lastName("B")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        appMembershipRepository.save(
                AppMembership.builder()
                        .app(app)
                        .appManager(memberA)
                        .status(AppMembershipStatus.ACTIVE)
                        .primaryOwner(false)
                        .build());

        appMembershipRepository.save(
                AppMembership.builder()
                        .app(app)
                        .appManager(memberB)
                        .status(AppMembershipStatus.ACTIVE)
                        .primaryOwner(false)
                        .build());

        String memberAToken = issuePlatformToken(memberA);

        mockMvc.perform(
                        post(
                                        "/api/v1/apps/{appId}/managers/{managerId}/transfer-ownership",
                                        app.getId(),
                                        memberB.getId())
                                .header(HttpHeaders.AUTHORIZATION, memberAToken))
                .andExpect(status().isForbidden());
    }
}
