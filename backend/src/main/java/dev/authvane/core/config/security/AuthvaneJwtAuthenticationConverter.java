package dev.authvane.core.config.security;

import dev.authvane.core.service.IssuerUriService;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class AuthvaneJwtAuthenticationConverter
        implements Converter<Jwt, AbstractAuthenticationToken> {

    private final IssuerUriService issuerUris;

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        String issuer = jwt.getIssuer().toString();
        List<GrantedAuthority> authorities = new ArrayList<>();

        if (issuerUris.forPlatform().equals(issuer)) {
            UUID managerId = UUID.fromString(jwt.getSubject());
            authorities.add(new SimpleGrantedAuthority("ROLE_PLATFORM_MANAGER"));
            AppManagerPrincipal principal = new AppManagerPrincipal(managerId);
            return new UsernamePasswordAuthenticationToken(principal, jwt, authorities);
        } else {
            UUID userId = UUID.fromString(jwt.getSubject());
            UUID appId = UUID.fromString(jwt.getClaimAsString("app_id"));
            UUID tenantId = UUID.fromString(jwt.getClaimAsString("tenant_id"));
            String clientId = jwt.getClaimAsString("client_id");
            List<String> roles = jwt.getClaimAsStringList("roles");
            if (roles != null) {
                for (String r : roles) {
                    authorities.add(new SimpleGrantedAuthority("ROLE_" + r));
                }
            }
            AppUserPrincipal principal =
                    new AppUserPrincipal(
                            userId, appId, tenantId, clientId, roles != null ? roles : List.of());
            return new UsernamePasswordAuthenticationToken(principal, jwt, authorities);
        }
    }
}
