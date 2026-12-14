package dev.authvane.core.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import dev.authvane.core.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
@AutoConfigureMockMvc
class UnsupportedMediaTypeTest {

    @Autowired private MockMvc mockMvc;

    @Test
    void formEncodedTokenRequestReturns415WithActionableMessage() throws Exception {
        mockMvc.perform(
                        post("/v1/demo/auth/token")
                                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                                .content(
                                        "grant_type=password&client_id=web&email=a@b.com&password=secret"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("unsupported_media_type"))
                .andExpect(
                        jsonPath("$.detail")
                                .value(
                                        "Send the token request as JSON (Content-Type: application/json)."));
    }

    @Test
    void plainTextTokenRequestReturns415WithActionableMessage() throws Exception {
        mockMvc.perform(
                        post("/v1/demo/auth/token")
                                .contentType(MediaType.TEXT_PLAIN)
                                .content("grantType=password"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("unsupported_media_type"))
                .andExpect(
                        jsonPath("$.detail")
                                .value(
                                        "Send the token request as JSON (Content-Type: application/json)."));
    }

    @Test
    void nonJsonRequestToOtherEndpointReturns415Not500() throws Exception {
        mockMvc.perform(
                        post("/v1/platform/auth/login")
                                .contentType(MediaType.TEXT_PLAIN)
                                .content("email=a@b.com"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("unsupported_media_type"))
                .andExpect(
                        jsonPath("$.detail")
                                .value("Unsupported Content-Type. Expected application/json."));
    }
}
