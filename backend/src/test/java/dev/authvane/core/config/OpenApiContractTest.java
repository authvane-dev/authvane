package dev.authvane.core.config;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import dev.authvane.core.support.IntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
@AutoConfigureMockMvc
class OpenApiContractTest {

    @Autowired private MockMvc mockMvc;

    @Value("${springdoc.api-docs.path:/v3/api-docs}")
    private String apiDocsPath;

    @Test
    @DisplayName("OpenAPI document matches security schemes, requirements, and responses")
    void testOpenApiContract() throws Exception {
        mockMvc.perform(get(apiDocsPath).accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                // 1. Global security contains bearerAuth
                .andExpect(jsonPath("$.security[*].bearerAuth").exists())
                // 2. components.securitySchemes.clientBasicAuth exists, type=http, scheme=basic
                .andExpect(jsonPath("$.components.securitySchemes.clientBasicAuth").exists())
                .andExpect(
                        jsonPath("$.components.securitySchemes.clientBasicAuth.type").value("http"))
                .andExpect(
                        jsonPath("$.components.securitySchemes.clientBasicAuth.scheme")
                                .value("basic"))
                // 3. POST /v1/{appSlug}/auth/token, POST /v1/platform/auth/login, GET
                // /{appSlug}/.well-known/jwks.json security is empty list; removed /auth/login
                // and /auth/refresh are absent
                .andExpect(jsonPath("$.paths['/v1/{appSlug}/auth/token'].post.security", empty()))
                .andExpect(jsonPath("$.paths['/v1/{appSlug}/auth/login']").doesNotExist())
                .andExpect(jsonPath("$.paths['/v1/{appSlug}/auth/refresh']").doesNotExist())
                .andExpect(jsonPath("$.paths['/v1/platform/auth/login'].post.security", empty()))
                .andExpect(
                        jsonPath(
                                "$.paths['/{appSlug}/.well-known/jwks.json'].get.security",
                                empty()))
                // 4. GET /v1/{appSlug}/service/role-permissions and PUT
                // /v1/{appSlug}/service/permissions security has only clientBasicAuth
                .andExpect(
                        jsonPath(
                                "$.paths['/v1/{appSlug}/service/role-permissions'].get.security",
                                hasSize(1)))
                .andExpect(
                        jsonPath(
                                        "$.paths['/v1/{appSlug}/service/role-permissions'].get.security[0].clientBasicAuth")
                                .exists())
                .andExpect(
                        jsonPath(
                                "$.paths['/v1/{appSlug}/service/permissions'].put.security",
                                hasSize(1)))
                .andExpect(
                        jsonPath(
                                        "$.paths['/v1/{appSlug}/service/permissions'].put.security[0].clientBasicAuth")
                                .exists())
                // 5. GET /v1/{appSlug}/service/role-permissions has 200, 304, 401; 200 defines ETag
                // and Cache-Control headers
                .andExpect(
                        jsonPath(
                                        "$.paths['/v1/{appSlug}/service/role-permissions'].get.responses['200']")
                                .exists())
                .andExpect(
                        jsonPath(
                                        "$.paths['/v1/{appSlug}/service/role-permissions'].get.responses['304']")
                                .exists())
                .andExpect(
                        jsonPath(
                                        "$.paths['/v1/{appSlug}/service/role-permissions'].get.responses['401']")
                                .exists())
                .andExpect(
                        jsonPath(
                                        "$.paths['/v1/{appSlug}/service/role-permissions'].get.responses['200'].headers.ETag")
                                .exists())
                .andExpect(
                        jsonPath(
                                        "$.paths['/v1/{appSlug}/service/role-permissions'].get.responses['200'].headers['Cache-Control']")
                                .exists())
                // 6. GET /api/v1/me has no security field of its own; uses global requirement
                .andExpect(jsonPath("$.paths['/api/v1/me'].get.security").doesNotExist());
    }
}
