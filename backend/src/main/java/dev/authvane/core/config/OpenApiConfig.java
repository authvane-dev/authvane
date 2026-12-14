package dev.authvane.core.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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

    @Bean
    @SuppressWarnings({"rawtypes", "unchecked"})
    public OpenApiCustomizer discriminatedOneOfSchemasCustomizer() {
        return openApi -> {
            if (openApi.getComponents() == null || openApi.getComponents().getSchemas() == null) {
                return;
            }
            Map<String, Schema> schemas = openApi.getComponents().getSchemas();
            for (Map.Entry<String, Schema> entry : schemas.entrySet()) {
                String parentName = entry.getKey();
                Schema<?> parentSchema = entry.getValue();
                if (parentSchema.getDiscriminator() == null
                        || parentSchema.getDiscriminator().getMapping() == null
                        || parentSchema.getOneOf() == null) {
                    continue;
                }
                String discriminatorProp = parentSchema.getDiscriminator().getPropertyName();
                String parentRef = "#/components/schemas/" + parentName;
                parentSchema.setProperties(null);
                parentSchema.setRequired(null);

                for (Map.Entry<String, String> mapping :
                        parentSchema.getDiscriminator().getMapping().entrySet()) {
                    String discriminatorValue = mapping.getKey();
                    String ref = mapping.getValue();
                    if (ref == null || !ref.startsWith("#/components/schemas/")) {
                        continue;
                    }
                    String subName = ref.substring("#/components/schemas/".length());
                    Schema<?> subSchema = schemas.get(subName);
                    if (subSchema == null) {
                        continue;
                    }
                    flattenParentRefFromAllOf(subSchema, parentRef);

                    Map<String, Schema> props = new LinkedHashMap<>();
                    StringSchema discSchema = new StringSchema();
                    discSchema.setEnum(List.of(discriminatorValue));
                    props.put(discriminatorProp, discSchema);
                    if (subSchema.getProperties() != null) {
                        props.putAll(subSchema.getProperties());
                    }
                    subSchema.setProperties(props);

                    List<String> required = new ArrayList<>();
                    required.add(discriminatorProp);
                    if (subSchema.getRequired() != null) {
                        for (String req : subSchema.getRequired()) {
                            if (!discriminatorProp.equals(req)) {
                                required.add(req);
                            }
                        }
                    }
                    subSchema.setRequired(required);
                    if (subSchema.getType() == null) {
                        subSchema.setType("object");
                    }
                }
            }
        };
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private void flattenParentRefFromAllOf(Schema<?> subSchema, String parentRef) {
        if (subSchema.getAllOf() == null) {
            return;
        }
        Map<String, Schema> mergedProps = new LinkedHashMap<>();
        List<String> mergedRequired = new ArrayList<>();
        for (Schema<?> part : subSchema.getAllOf()) {
            if (parentRef.equals(part.get$ref())) {
                continue;
            }
            if (part.getProperties() != null) {
                mergedProps.putAll(part.getProperties());
            }
            if (part.getRequired() != null) {
                mergedRequired.addAll(part.getRequired());
            }
        }
        subSchema.setAllOf(null);
        if (!mergedProps.isEmpty()) {
            Map<String, Schema> existing = subSchema.getProperties();
            if (existing != null) {
                mergedProps.putAll(existing);
            }
            subSchema.setProperties(mergedProps);
        }
        if (!mergedRequired.isEmpty()) {
            List<String> existingReq = subSchema.getRequired();
            if (existingReq != null) {
                mergedRequired.addAll(existingReq);
            }
            subSchema.setRequired(mergedRequired);
        }
    }
}
