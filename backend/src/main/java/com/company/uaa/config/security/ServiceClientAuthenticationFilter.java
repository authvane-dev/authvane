package com.company.uaa.config.security;

import com.company.uaa.controller.error.ApiException;
import com.company.uaa.controller.error.ErrorCode;
import com.company.uaa.model.entity.App;
import com.company.uaa.service.app.AppResolverService;
import com.company.uaa.service.client.AuthenticatedClient;
import com.company.uaa.service.client.ClientAuthenticatorService;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Slf4j
@Component
@RequiredArgsConstructor
public class ServiceClientAuthenticationFilter extends OncePerRequestFilter {

    private static final Pattern SERVICE_PATH_PATTERN =
            Pattern.compile("^/([^/]+)/service(?:/.*)?$");
    private static final String PROBLEM_BASE_URL = "https://uaa.company.com/problems/";

    private final AppResolverService appResolver;
    private final ClientAuthenticatorService clientAuthenticator;
    private final ObjectMapper objectMapper;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return !SERVICE_PATH_PATTERN.matcher(path).matches();
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        Matcher matcher = SERVICE_PATH_PATTERN.matcher(request.getRequestURI());
        if (!matcher.matches()) {
            filterChain.doFilter(request, response);
            return;
        }

        String appSlug = matcher.group(1);

        App app;
        try {
            app = appResolver.requireActiveBySlug(appSlug);
        } catch (ApiException e) {
            writeProblem(
                    response,
                    e.getErrorCode().getHttpStatus(),
                    e.getErrorCode(),
                    e.getMessage(),
                    null);
            return;
        }

        String authHeader = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (authHeader == null || authHeader.isBlank()) {
            writeProblem(
                    response,
                    HttpStatus.UNAUTHORIZED,
                    ErrorCode.INVALID_CLIENT,
                    "Missing Authorization header",
                    "Basic realm=\"UAA Service API\"");
            return;
        }

        try {
            AuthenticatedClient client =
                    clientAuthenticator.authenticateConfidential(app.getId(), authHeader);
            ServiceClientPrincipal principal = new ServiceClientPrincipal(client.id(), app.getId());
            var authentication =
                    new UsernamePasswordAuthenticationToken(
                            principal,
                            null,
                            List.of(new SimpleGrantedAuthority("ROLE_SERVICE_CLIENT")));
            SecurityContextHolder.getContext().setAuthentication(authentication);
            filterChain.doFilter(request, response);
        } catch (ApiException e) {
            writeProblem(
                    response,
                    HttpStatus.UNAUTHORIZED,
                    ErrorCode.INVALID_CLIENT,
                    e.getMessage(),
                    "Basic realm=\"UAA Service API\"");
        }
    }

    private void writeProblem(
            HttpServletResponse response,
            HttpStatus status,
            ErrorCode errorCode,
            String detail,
            String wwwAuthenticate)
            throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        if (wwwAuthenticate != null) {
            response.setHeader(HttpHeaders.WWW_AUTHENTICATE, wwwAuthenticate);
        }

        java.util.Map<String, Object> problem = new java.util.LinkedHashMap<>();
        problem.put("type", PROBLEM_BASE_URL + errorCode.getCode());
        problem.put("title", errorCode.getTitle());
        problem.put("status", status.value());
        problem.put("detail", detail);
        problem.put("code", errorCode.getCode());

        objectMapper.writeValue(response.getOutputStream(), problem);
    }
}
