package dev.authvane.core.controller;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.authvane.core.config.AuthvaneProperties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.http.ProblemDetail;

class ProblemDetailsFactoryTest {

    private ProblemDetailsFactory problemDetailsFactory;

    @BeforeEach
    void setUp() {
        AuthvaneProperties properties = new AuthvaneProperties();
        problemDetailsFactory = new ProblemDetailsFactory(properties, new ObjectMapper());
    }

    @AfterEach
    void tearDown() {
        MDC.clear();
    }

    @Test
    @DisplayName("Should include traceId property when traceId is present in MDC")
    void testCreateWithTraceIdInMdc() {
        String expectedTraceId = "4bf92f3577b34da6a3ce929d0e0e4736";
        MDC.put("traceId", expectedTraceId);

        ProblemDetail problem = problemDetailsFactory.create(ErrorCode.NOT_FOUND, "x");

        assertNotNull(problem.getProperties());
        assertEquals(expectedTraceId, problem.getProperties().get("traceId"));
    }

    @Test
    @DisplayName("Should not include traceId property when MDC is empty")
    void testCreateWithoutTraceIdInMdc() {
        ProblemDetail problem = problemDetailsFactory.create(ErrorCode.NOT_FOUND, "x");

        if (problem.getProperties() != null) {
            assertNull(problem.getProperties().get("traceId"));
        }
    }
}
