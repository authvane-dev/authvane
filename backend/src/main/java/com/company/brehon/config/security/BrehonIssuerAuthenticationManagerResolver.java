package com.company.brehon.config.security;

import com.company.brehon.service.AppIssuerStatusService;
import com.company.brehon.service.IssuerUriService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationManagerResolver;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationProvider;
import org.springframework.security.oauth2.server.resource.authentication.JwtIssuerAuthenticationManagerResolver;
import org.springframework.stereotype.Component;

@Component
public class BrehonIssuerAuthenticationManagerResolver
        implements AuthenticationManagerResolver<HttpServletRequest> {

    private final JwtIssuerAuthenticationManagerResolver delegate;

    public BrehonIssuerAuthenticationManagerResolver(
            BrehonJwtDecoders brehonJwtDecoders,
            BrehonJwtAuthenticationConverter brehonJwtAuthenticationConverter,
            AppIssuerStatusService appIssuerStatus,
            IssuerUriService issuerUris) {

        this.delegate =
                new JwtIssuerAuthenticationManagerResolver(
                        issuer -> {
                            if (issuerUris.forPlatform().equals(issuer)) {
                                JwtDecoder decoder = brehonJwtDecoders.getDecoder(issuer);
                                if (decoder != null) {
                                    JwtAuthenticationProvider provider =
                                            new JwtAuthenticationProvider(decoder);
                                    provider.setJwtAuthenticationConverter(
                                            brehonJwtAuthenticationConverter);
                                    return provider::authenticate;
                                }
                            }

                            String appSlug = brehonJwtDecoders.extractSlug(issuer);
                            if (appSlug != null && appIssuerStatus.isActive(appSlug)) {
                                JwtDecoder decoder = brehonJwtDecoders.getDecoder(issuer);
                                if (decoder != null) {
                                    JwtAuthenticationProvider provider =
                                            new JwtAuthenticationProvider(decoder);
                                    provider.setJwtAuthenticationConverter(
                                            brehonJwtAuthenticationConverter);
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
