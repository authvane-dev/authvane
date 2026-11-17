package com.company.uaa.config.security;

import com.company.uaa.controller.error.ApiException;
import com.company.uaa.controller.error.ErrorCode;
import com.company.uaa.controller.error.ProblemDetailsFactory;
import com.company.uaa.model.entity.App;
import com.company.uaa.service.app.AppResolverService;
import com.company.uaa.service.client.AuthenticatedClient;
import com.company.uaa.service.client.ClientAuthenticatorService;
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

    private final AppResolverService appResolver;
    private final ClientAuthenticatorService clientAuthenticator;
    private final ProblemDetailsFactory problemDetailsFactory;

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
            problemDetailsFactory.write(response, e.getErrorCode(), e.getMessage(), null);
            return;
        }

        String authHeader = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (authHeader == null || authHeader.isBlank()) {
            problemDetailsFactory.write(
                    response,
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
            problemDetailsFactory.write(
                    response,
                    ErrorCode.INVALID_CLIENT,
                    e.getMessage(),
                    "Basic realm=\"UAA Service API\"");
        }
    }
}
