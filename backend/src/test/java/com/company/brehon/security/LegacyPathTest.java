package com.company.brehon.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.brehon.support.IntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
@AutoConfigureMockMvc
class LegacyPathTest {

    @Autowired private MockMvc mockMvc;

    @Test
    @DisplayName("Legacy unversioned endpoints are denied with non-2xx status")
    void testLegacyPathsAreDenied() throws Exception {
        mockMvc.perform(
                        post("/platform/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}"))
                .andExpect(
                        result -> {
                            int status = result.getResponse().getStatus();
                            org.junit.jupiter.api.Assertions.assertTrue(
                                    status < 200 || status >= 300,
                                    "Expected non-2xx status, but got " + status);
                        });

        mockMvc.perform(
                        post("/acme/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}"))
                .andExpect(
                        result -> {
                            int status = result.getResponse().getStatus();
                            org.junit.jupiter.api.Assertions.assertTrue(
                                    status < 200 || status >= 300,
                                    "Expected non-2xx status, but got " + status);
                        });

        mockMvc.perform(
                        put("/acme/service/permissions")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}"))
                .andExpect(
                        result -> {
                            int status = result.getResponse().getStatus();
                            org.junit.jupiter.api.Assertions.assertTrue(
                                    status < 200 || status >= 300,
                                    "Expected non-2xx status, but got " + status);
                        });
    }
}
