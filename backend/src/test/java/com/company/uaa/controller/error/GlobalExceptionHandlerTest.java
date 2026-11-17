package com.company.uaa.controller.error;

import static org.junit.jupiter.api.Assertions.*;

import com.company.uaa.config.UaaProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.access.AccessDeniedException;

class GlobalExceptionHandlerTest {

    private GlobalExceptionHandler exceptionHandler;
    private MockHttpServletRequest request;

    @BeforeEach
    void setUp() {
        UaaProperties properties = new UaaProperties();
        ProblemDetailsFactory problemDetailsFactory =
                new ProblemDetailsFactory(properties, new ObjectMapper());
        exceptionHandler = new GlobalExceptionHandler(problemDetailsFactory);
        request = new MockHttpServletRequest();
    }

    @Test
    @DisplayName("Should handle ApiException with proper ProblemDetail structure")
    void testHandleApiException() {
        ApiException ex = new ApiException(ErrorCode.NOT_FOUND, "User not found");
        ResponseEntity<ProblemDetail> response = exceptionHandler.handleApiException(ex, request);

        assertEquals(HttpStatus.NOT_FOUND, response.getStatusCode());
        assertEquals(MediaType.APPLICATION_PROBLEM_JSON, response.getHeaders().getContentType());

        ProblemDetail problem = response.getBody();
        assertNotNull(problem);
        assertEquals("Resource Not Found", problem.getTitle());
        assertEquals("User not found", problem.getDetail());
        assertEquals("not_found", problem.getProperties().get("code"));
        assertEquals("http://localhost:8080/problems/not_found", problem.getType().toString());
    }

    @Test
    @DisplayName("Should add Retry-After header when rate limited")
    void testHandleRateLimitedApiException() {
        ApiException ex = new ApiException(ErrorCode.RATE_LIMITED, "Too many requests", 30L);
        ResponseEntity<ProblemDetail> response = exceptionHandler.handleApiException(ex, request);

        assertEquals(HttpStatus.TOO_MANY_REQUESTS, response.getStatusCode());
        assertEquals("30", response.getHeaders().getFirst(HttpHeaders.RETRY_AFTER));
        assertEquals("rate_limited", response.getBody().getProperties().get("code"));
        assertEquals(
                "http://localhost:8080/problems/rate_limited",
                response.getBody().getType().toString());
    }

    @Test
    @DisplayName("Should handle AccessDeniedException as FORBIDDEN")
    void testHandleAccessDenied() {
        AccessDeniedException ex = new AccessDeniedException("Access is denied");
        ResponseEntity<ProblemDetail> response = exceptionHandler.handleAccessDenied(ex);

        assertEquals(HttpStatus.FORBIDDEN, response.getStatusCode());
        assertEquals("forbidden", response.getBody().getProperties().get("code"));
        assertEquals("Access to this resource is forbidden", response.getBody().getDetail());
        assertEquals(
                "http://localhost:8080/problems/forbidden",
                response.getBody().getType().toString());
    }

    @Test
    @DisplayName("Should handle unexpected Exception as INTERNAL_ERROR without leaking details")
    void testHandleUnexpectedException() {
        RuntimeException ex = new RuntimeException("Database password failed");
        ResponseEntity<ProblemDetail> response = exceptionHandler.handleUnexpectedException(ex);

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, response.getStatusCode());
        assertEquals("internal_error", response.getBody().getProperties().get("code"));
        assertEquals("An internal server error occurred", response.getBody().getDetail());
        assertEquals(
                "http://localhost:8080/problems/internal_error",
                response.getBody().getType().toString());
    }
}
