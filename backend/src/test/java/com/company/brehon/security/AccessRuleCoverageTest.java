package com.company.brehon.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.company.brehon.controller.Access;
import com.company.brehon.support.IntegrationTest;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

@IntegrationTest
class AccessRuleCoverageTest {

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping handlerMapping;

    @Test
    @DisplayName("Every /api/v1 handler method declares exactly one @Access annotation")
    void everyManagementHandlerDeclaresExactlyOneAccessRule() {
        Map<RequestMappingInfo, HandlerMethod> handlerMethods = handlerMapping.getHandlerMethods();
        List<String> missing = new ArrayList<>();

        for (Map.Entry<RequestMappingInfo, HandlerMethod> entry : handlerMethods.entrySet()) {
            RequestMappingInfo info = entry.getKey();
            HandlerMethod handlerMethod = entry.getValue();

            Set<String> patterns = info.getPatternValues();
            boolean isManagementApi =
                    patterns.stream().anyMatch(p -> p != null && p.startsWith("/api/v1"));

            if (isManagementApi) {
                Access access = handlerMethod.getMethodAnnotation(Access.class);
                if (access == null) {
                    missing.add(
                            handlerMethod.getBeanType().getSimpleName()
                                    + "#"
                                    + handlerMethod.getMethod().getName());
                }
            }
        }

        assertThat(missing)
                .withFailMessage("The following handlers are missing @Access: %s", missing)
                .isEmpty();
    }

    @Test
    @DisplayName("No handler outside /api/v1 declares @Access annotation")
    void noHandlerOutsideManagementApiDeclaresAccessRule() {
        Map<RequestMappingInfo, HandlerMethod> handlerMethods = handlerMapping.getHandlerMethods();
        List<String> unexpected = new ArrayList<>();

        for (Map.Entry<RequestMappingInfo, HandlerMethod> entry : handlerMethods.entrySet()) {
            RequestMappingInfo info = entry.getKey();
            HandlerMethod handlerMethod = entry.getValue();

            Set<String> patterns = info.getPatternValues();
            boolean isManagementApi =
                    patterns.stream().anyMatch(p -> p != null && p.startsWith("/api/v1"));

            if (!isManagementApi) {
                Access access = handlerMethod.getMethodAnnotation(Access.class);
                if (access != null) {
                    unexpected.add(
                            handlerMethod.getBeanType().getSimpleName()
                                    + "#"
                                    + handlerMethod.getMethod().getName());
                }
            }
        }

        assertThat(unexpected)
                .withFailMessage(
                        "The following handlers outside /api/v1 unexpectedly declare @Access: %s",
                        unexpected)
                .isEmpty();
    }
}
