package com.company.uaa.config.security;

import com.company.uaa.model.entity.App;
import com.company.uaa.model.enums.AppStatus;
import com.company.uaa.repository.AppRepository;
import com.company.uaa.service.token.IssuerUriService;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Optional;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationManagerResolver;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationProvider;
import org.springframework.security.oauth2.server.resource.authentication.JwtIssuerAuthenticationManagerResolver;
import org.springframework.stereotype.Component;

@Component
public class UaaIssuerAuthenticationManagerResolver
        implements AuthenticationManagerResolver<HttpServletRequest> {

    private final JwtIssuerAuthenticationManagerResolver delegate;

    public UaaIssuerAuthenticationManagerResolver(
            UaaJwtDecoders uaaJwtDecoders,
            UaaJwtAuthenticationConverter uaaJwtAuthenticationConverter,
            AppRepository appRepository,
            IssuerUriService issuerUris) {

        this.delegate =
                new JwtIssuerAuthenticationManagerResolver(
                        issuer -> {
                            if (issuerUris.forPlatform().equals(issuer)) {
                                JwtDecoder decoder = uaaJwtDecoders.getDecoder(issuer);
                                if (decoder != null) {
                                    JwtAuthenticationProvider provider =
                                            new JwtAuthenticationProvider(decoder);
                                    provider.setJwtAuthenticationConverter(
                                            uaaJwtAuthenticationConverter);
                                    return provider::authenticate;
                                }
                            }

                            String appSlug = uaaJwtDecoders.extractSlug(issuer);
                            if (appSlug != null) {
                                Optional<App> app = appRepository.findBySlug(appSlug);
                                if (app.isPresent() && app.get().getStatus() == AppStatus.ACTIVE) {
                                    JwtDecoder decoder = uaaJwtDecoders.getDecoder(issuer);
                                    if (decoder != null) {
                                        JwtAuthenticationProvider provider =
                                                new JwtAuthenticationProvider(decoder);
                                        provider.setJwtAuthenticationConverter(
                                                uaaJwtAuthenticationConverter);
                                        return provider::authenticate;
                                    }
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
