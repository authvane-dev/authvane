package com.authvane.core.controller;

import com.authvane.core.config.AuthvaneProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class ProblemDetailsFactory {

    private final AuthvaneProperties authvaneProperties;
    private final ObjectMapper objectMapper;

    public ProblemDetail create(ErrorCode errorCode, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(errorCode.getHttpStatus(), detail);
        problem.setTitle(errorCode.getTitle());
        problem.setType(URI.create(problemBaseUrl() + errorCode.getCode()));
        problem.setProperty("code", errorCode.getCode());
        String traceId = org.slf4j.MDC.get("traceId");
        if (traceId != null && !traceId.isBlank()) {
            problem.setProperty("traceId", traceId);
        }
        return problem;
    }

    public void write(
            HttpServletResponse response,
            ErrorCode errorCode,
            String detail,
            String wwwAuthenticateOrNull)
            throws IOException {
        ProblemDetail problem = create(errorCode, detail);
        response.setStatus(errorCode.getHttpStatus().value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        if (wwwAuthenticateOrNull != null) {
            response.setHeader(HttpHeaders.WWW_AUTHENTICATE, wwwAuthenticateOrNull);
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("type", problem.getType().toString());
        body.put("title", problem.getTitle());
        body.put("status", problem.getStatus());
        body.put("detail", problem.getDetail());
        body.put("code", errorCode.getCode());
        Object traceId =
                problem.getProperties() != null ? problem.getProperties().get("traceId") : null;
        if (traceId != null) {
            body.put("traceId", traceId);
        }
        objectMapper.writeValue(response.getOutputStream(), body);
    }

    private String problemBaseUrl() {
        String baseUrl = authvaneProperties.getPublicBaseUrl();
        while (baseUrl.endsWith("/")) {
            baseUrl = baseUrl.substring(0, baseUrl.length() - 1);
        }
        return baseUrl + "/problems/";
    }
}
