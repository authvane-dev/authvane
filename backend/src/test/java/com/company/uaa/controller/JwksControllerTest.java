package com.company.uaa.controller;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.company.uaa.model.entity.App;
import com.company.uaa.model.enums.AppStatus;
import com.company.uaa.repository.AppRepository;
import com.company.uaa.service.crypto.SigningKeyService;
import com.company.uaa.support.IntegrationTest;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
@AutoConfigureMockMvc
class JwksControllerTest {

    @Autowired private MockMvc mockMvc;

    @Autowired private AppRepository appRepository;

    @Autowired private SigningKeyService signingKeyService;

    @Test
    @DisplayName("GET /platform/.well-known/jwks.json returns public keys and cache control header")
    void testPlatformJwks() throws Exception {
        mockMvc.perform(get("/platform/.well-known/jwks.json").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", containsString("max-age=300")))
                .andExpect(header().string("Cache-Control", containsString("public")))
                .andExpect(jsonPath("$.keys", not(empty())))
                .andExpect(jsonPath("$.keys[0].kty").value("RSA"))
                .andExpect(jsonPath("$.keys[0].alg").value("RS256"))
                .andExpect(jsonPath("$.keys[0].use").value("sig"))
                .andExpect(jsonPath("$.keys[0].kid").isNotEmpty())
                .andExpect(jsonPath("$.keys[0].n").isNotEmpty())
                .andExpect(jsonPath("$.keys[0].e").isNotEmpty())
                // Ensure private key params are not present
                .andExpect(jsonPath("$.keys[0].d").doesNotExist())
                .andExpect(jsonPath("$.keys[0].p").doesNotExist())
                .andExpect(jsonPath("$.keys[0].q").doesNotExist());
    }

    @Test
    @DisplayName("GET /{appSlug}/.well-known/jwks.json returns app keys without private key fields")
    void testAppJwks() throws Exception {
        App app =
                appRepository.save(
                        App.builder()
                                .slug("jwks-app-" + UUID.randomUUID())
                                .name("JWKS Test App")
                                .status(AppStatus.ACTIVE)
                                .build());

        signingKeyService.createActiveKey(app.getId());

        mockMvc.perform(
                        get("/" + app.getSlug() + "/.well-known/jwks.json")
                                .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", containsString("max-age=300")))
                .andExpect(jsonPath("$.keys", hasSize(1)))
                .andExpect(jsonPath("$.keys[0].kid").isNotEmpty())
                .andExpect(jsonPath("$.keys[0].d").doesNotExist());
    }

    @Test
    @DisplayName("GET /{appSlug}/.well-known/jwks.json returns 404 for unknown or non-active app")
    void testUnknownOrDisabledAppReturns404() throws Exception {
        // Unknown app
        mockMvc.perform(get("/non-existent-app/.well-known/jwks.json"))
                .andExpect(status().isNotFound());

        // Suspended app
        App disabledApp =
                appRepository.save(
                        App.builder()
                                .slug("disabled-app-" + UUID.randomUUID())
                                .name("Disabled App")
                                .status(AppStatus.DISABLED)
                                .build());

        mockMvc.perform(get("/" + disabledApp.getSlug() + "/.well-known/jwks.json"))
                .andExpect(status().isNotFound());
    }
}
