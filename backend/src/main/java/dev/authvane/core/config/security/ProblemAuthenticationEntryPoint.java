package dev.authvane.core.config.security;

import dev.authvane.core.controller.ErrorCode;
import dev.authvane.core.controller.ProblemDetailsFactory;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class ProblemAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private final ProblemDetailsFactory problemDetailsFactory;

    @Override
    public void commence(
            HttpServletRequest request,
            HttpServletResponse response,
            AuthenticationException authException)
            throws IOException {
        problemDetailsFactory.write(
                response,
                ErrorCode.UNAUTHORIZED,
                "Authentication is required or the access token is invalid",
                "Bearer");
    }
}
