package dev.authvane.core.config;

import dev.authvane.core.config.security.AppUserTokenAuthenticationManagerResolver;
import dev.authvane.core.config.security.AuthvaneCorsConfigurationSource;
import dev.authvane.core.config.security.AuthvaneIssuerAuthenticationManagerResolver;
import dev.authvane.core.config.security.ProblemAccessDeniedHandler;
import dev.authvane.core.config.security.ProblemAuthenticationEntryPoint;
import dev.authvane.core.config.security.ServiceClientAuthenticationFilter;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@EnableWebSecurity
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@RequiredArgsConstructor
public class SecurityConfig {

    private final AuthvaneIssuerAuthenticationManagerResolver authenticationManagerResolver;
    private final AppUserTokenAuthenticationManagerResolver
            appUserTokenAuthenticationManagerResolver;
    private final ProblemAuthenticationEntryPoint authenticationEntryPoint;
    private final ProblemAccessDeniedHandler accessDeniedHandler;
    private final AuthvaneCorsConfigurationSource corsConfigurationSource;
    private final ServiceClientAuthenticationFilter serviceClientAuthenticationFilter;

    @Bean
    @Order(1)
    public SecurityFilterChain accountSecurityFilterChain(HttpSecurity http) throws Exception {
        http.securityMatcher("/v1/*/account/**")
                .csrf(AbstractHttpConfigurer::disable)
                .cors(cors -> cors.configurationSource(corsConfigurationSource))
                .sessionManagement(
                        session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth.anyRequest().authenticated())
                .oauth2ResourceServer(
                        oauth2 ->
                                oauth2.authenticationManagerResolver(
                                                appUserTokenAuthenticationManagerResolver)
                                        .authenticationEntryPoint(authenticationEntryPoint)
                                        .accessDeniedHandler(accessDeniedHandler));

        return http.build();
    }

    @Bean
    @Order(2)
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
