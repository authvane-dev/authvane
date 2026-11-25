package com.authvane.core.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import java.util.List;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI customOpenAPI() {
        return new OpenAPI()
                .info(
                        new Info()
                                .title("Authvane Server API")
                                .version("1.0.0")
                                .description(
                                        "Headless identity and access management API for multi-tenant applications."))
                .servers(
                        List.of(
                                new Server()
                                        .url("http://localhost:8080")
                                        .description("Local Development Server")))
                .components(
                        new Components()
                                .addSecuritySchemes(
                                        "bearerAuth",
                                        new SecurityScheme()
                                                .type(SecurityScheme.Type.HTTP)
                                                .scheme("bearer")
                                                .bearerFormat("JWT")
                                                .description(
                                                        "Access token of an App Manager or a tenant user."))
                                .addSecuritySchemes(
                                        "clientBasicAuth",
                                        new SecurityScheme()
                                                .type(SecurityScheme.Type.HTTP)
                                                .scheme("basic")
                                                .description(
                                                        "Client ID and client secret of a CONFIDENTIAL client, sent as HTTP Basic credentials.")))
                .addSecurityItem(new SecurityRequirement().addList("bearerAuth"));
    }

    @Bean
    public OpenApiCustomizer defaultJsonMediaTypesCustomizer() {
        return openApi -> {
            if (openApi.getPaths() != null) {
                openApi.getPaths()
                        .values()
                        .forEach(
                                pathItem -> {
                                    pathItem.readOperations()
                                            .forEach(
                                                    operation -> {
                                                        if (operation.getResponses() != null) {
                                                            operation
                                                                    .getResponses()
                                                                    .values()
                                                                    .forEach(
                                                                            response -> {
                                                                                Content content =
                                                                                        response
                                                                                                .getContent();
                                                                                if (content != null
                                                                                        && content
                                                                                                .containsKey(
                                                                                                        "*/*")) {
                                                                                    MediaType
                                                                                            mediaType =
                                                                                                    content
                                                                                                            .remove(
                                                                                                                    "*/*");
                                                                                    content.put(
                                                                                            org
                                                                                                    .springframework
                                                                                                    .http
                                                                                                    .MediaType
                                                                                                    .APPLICATION_JSON_VALUE,
                                                                                            mediaType);
                                                                                }
                                                                            });
                                                        }
                                                    });
                                });
            }
        };
    }
}
