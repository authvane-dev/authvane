package com.company.uaa.controller.management;

import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import com.company.uaa.service.token.AccessTokenIssuerService;
import com.company.uaa.service.token.IssuedAccessToken;
import com.company.uaa.support.IntegrationTest;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
@AutoConfigureMockMvc
class AppManagerMembershipTest {

    @Autowired private MockMvc mockMvc;

    @Autowired private AppManagerRepository appManagerRepository;

    @Autowired private AppMembershipRepository appMembershipRepository;

    @Autowired private AppProvisioningService appProvisioningService;

    @Autowired private AccessTokenIssuerService accessTokenIssuer;

    private String issuePlatformToken(AppManager manager) {
        IssuedAccessToken token = accessTokenIssuer.issueForAppManager(manager);
        return "Bearer " + token.tokenValue();
    }

    @Test
    @DisplayName(
            "07.3: Primary Owner can list managers and remove another member; removed member receives 403 immediately")
    void testPrimaryOwnerRemovesMember() throws Exception {
        AppManager owner =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("owner-rm-" + UUID.randomUUID() + "@example.com")
                                .firstName("Owner")
                                .lastName("Remove")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        App app =
                appProvisioningService.createApp(
                        owner.getId(),
                        "Remove App 1",
                        "rm-app-" + UUID.randomUUID().toString().substring(0, 8));

        AppManager member =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("member-rm-" + UUID.randomUUID() + "@example.com")
                                .firstName("Member")
                                .lastName("Remove")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        appMembershipRepository.save(
                AppMembership.builder()
                        .app(app)
                        .appManager(member)
                        .status(AppMembershipStatus.ACTIVE)
                        .primaryOwner(false)
                        .build());

        String ownerToken = issuePlatformToken(owner);
        String memberToken = issuePlatformToken(member);

        // Verify member can currently access the app
        mockMvc.perform(
                        get("/api/v1/apps/{appId}", app.getId())
                                .header(HttpHeaders.AUTHORIZATION, memberToken))
                .andExpect(status().isOk());

        // List managers
        mockMvc.perform(
                        get("/api/v1/apps/{appId}/managers", app.getId())
                                .header(HttpHeaders.AUTHORIZATION, ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)));

        // Owner removes the member
        mockMvc.perform(
                        delete(
                                        "/api/v1/apps/{appId}/managers/{managerId}",
                                        app.getId(),
                                        member.getId())
                                .header(HttpHeaders.AUTHORIZATION, ownerToken))
                .andExpect(status().isNoContent());

        // Membership record is removed from DB
        assertTrue(
                appMembershipRepository
                        .findByAppIdAndAppManagerId(app.getId(), member.getId())
                        .isEmpty());

        // Member's next request immediately returns 403
        mockMvc.perform(
                        get("/api/v1/apps/{appId}", app.getId())
                                .header(HttpHeaders.AUTHORIZATION, memberToken))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName(
            "07.3: Ordinary member cannot remove another member (403), but can remove themselves (leave)")
    void testOrdinaryMemberCannotRemoveOthersButCanLeave() throws Exception {
        AppManager owner =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("owner-leave-" + UUID.randomUUID() + "@example.com")
                                .firstName("Owner")
                                .lastName("Leave")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        App app =
                appProvisioningService.createApp(
                        owner.getId(),
                        "Leave App",
                        "leave-app-" + UUID.randomUUID().toString().substring(0, 8));

        AppManager memberA =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("memberA-" + UUID.randomUUID() + "@example.com")
                                .firstName("Member")
                                .lastName("A")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        AppManager memberB =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("memberB-" + UUID.randomUUID() + "@example.com")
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

        // Member A tries to remove Member B -> 403 Forbidden
        mockMvc.perform(
                        delete(
                                        "/api/v1/apps/{appId}/managers/{managerId}",
                                        app.getId(),
                                        memberB.getId())
                                .header(HttpHeaders.AUTHORIZATION, memberAToken))
                .andExpect(status().isForbidden());

        // Member A removes themselves -> 204 No Content
        mockMvc.perform(
                        delete(
                                        "/api/v1/apps/{appId}/managers/{managerId}",
                                        app.getId(),
                                        memberA.getId())
                                .header(HttpHeaders.AUTHORIZATION, memberAToken))
                .andExpect(status().isNoContent());

        assertTrue(
                appMembershipRepository
                        .findByAppIdAndAppManagerId(app.getId(), memberA.getId())
                        .isEmpty());
    }

    @Test
    @DisplayName("07.3: Primary Owner cannot remove themselves or leave (409 OWNER_CANNOT_LEAVE)")
    void testPrimaryOwnerCannotLeave() throws Exception {
        AppManager owner =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("owner-noleave-" + UUID.randomUUID() + "@example.com")
                                .firstName("Owner")
                                .lastName("NoLeave")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        App app =
                appProvisioningService.createApp(
                        owner.getId(),
                        "NoLeave App",
                        "noleave-app-" + UUID.randomUUID().toString().substring(0, 8));
        String ownerToken = issuePlatformToken(owner);

        mockMvc.perform(
                        delete(
                                        "/api/v1/apps/{appId}/managers/{managerId}",
                                        app.getId(),
                                        owner.getId())
                                .header(HttpHeaders.AUTHORIZATION, ownerToken))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("owner_cannot_leave"));
    }
}
