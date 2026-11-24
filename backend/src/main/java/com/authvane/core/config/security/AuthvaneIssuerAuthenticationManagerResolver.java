package com.authvane.core.config.security;

import com.authvane.core.service.AppIssuerStatusService;
import com.authvane.core.service.IssuerUriService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationManagerResolver;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationProvider;
import org.springframework.security.oauth2.server.resource.authentication.JwtIssuerAuthenticationManagerResolver;
import org.springframework.stereotype.Component;

@Component
public class AuthvaneIssuerAuthenticationManagerResolver
        implements AuthenticationManagerResolver<HttpServletRequest> {

    private final JwtIssuerAuthenticationManagerResolver delegate;

    public AuthvaneIssuerAuthenticationManagerResolver(
            AuthvaneJwtDecoders authvaneJwtDecoders,
            AuthvaneJwtAuthenticationConverter authvaneJwtAuthenticationConverter,
            AppIssuerStatusService appIssuerStatus,
            IssuerUriService issuerUris) {

        this.delegate =
                new JwtIssuerAuthenticationManagerResolver(
                        issuer -> {
                            if (issuerUris.forPlatform().equals(issuer)) {
                                JwtDecoder decoder = authvaneJwtDecoders.getDecoder(issuer);
                                if (decoder != null) {
                                    JwtAuthenticationProvider provider =
                                            new JwtAuthenticationProvider(decoder);
                                    provider.setJwtAuthenticationConverter(
                                            authvaneJwtAuthenticationConverter);
                                    return provider::authenticate;
                                }
                            }

                            String appSlug = authvaneJwtDecoders.extractSlug(issuer);
                            if (appSlug != null && appIssuerStatus.isActive(appSlug)) {
                                JwtDecoder decoder = authvaneJwtDecoders.getDecoder(issuer);
                                if (decoder != null) {
                                    JwtAuthenticationProvider provider =
                                            new JwtAuthenticationProvider(decoder);
                                    provider.setJwtAuthenticationConverter(
                                            authvaneJwtAuthenticationConverter);
                                    return provider::authenticate;
                                }
                            }
                            return null;
                        });
    }

    @Override
    public AuthenticationManager resolve(HttpServletRequest request) {
        return delegate.resolve(request);
    }
}
