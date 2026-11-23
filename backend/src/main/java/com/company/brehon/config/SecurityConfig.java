package com.company.brehon.config;

import com.company.brehon.config.security.ProblemAccessDeniedHandler;
import com.company.brehon.config.security.ProblemAuthenticationEntryPoint;
import com.company.brehon.config.security.ServiceClientAuthenticationFilter;
import com.company.brehon.config.security.BrehonCorsConfigurationSource;
import com.company.brehon.config.security.BrehonIssuerAuthenticationManagerResolver;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@EnableWebSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final BrehonIssuerAuthenticationManagerResolver authenticationManagerResolver;
    private final ProblemAuthenticationEntryPoint authenticationEntryPoint;
    private final ProblemAccessDeniedHandler accessDeniedHandler;
    private final BrehonCorsConfigurationSource corsConfigurationSource;
    private final ServiceClientAuthenticationFilter serviceClientAuthenticationFilter;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http.csrf(AbstractHttpConfigurer::disable)
                .cors(cors -> cors.configurationSource(corsConfigurationSource))
                .sessionManagement(
                        session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(
                        auth ->
                                auth.requestMatchers(
                                                "/v1/platform/auth/**",
                                                "/v1/*/auth/**",
                                                "/platform/.well-known/**",
                                                "/*/.well-known/**",
                                                "/.well-known/**",
                                                "/actuator/**",
                                                "/v3/api-docs/**",
                                                "/swagger-ui/**",
                                                "/swagger-ui.html")
                                        .permitAll()
                                        .requestMatchers("/v1/*/service/**")
                                        .hasAuthority("ROLE_SERVICE_CLIENT")
                                        .requestMatchers("/api/v1/**")
                                        .authenticated()
                                        .anyRequest()
                                        .denyAll())
                .addFilterBefore(
                        serviceClientAuthenticationFilter, BearerTokenAuthenticationFilter.class)
                .oauth2ResourceServer(
                        oauth2 ->
                                oauth2.authenticationManagerResolver(authenticationManagerResolver)
                                        .authenticationEntryPoint(authenticationEntryPoint)
                                        .accessDeniedHandler(accessDeniedHandler));

        return http.build();
    }
}
