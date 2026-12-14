package dev.authvane.core.service;

import dev.authvane.core.model.User;
import java.util.Map;
import java.util.Set;

/** Builds OIDC user claims for ID tokens and the userinfo endpoint based on granted scopes. */
public interface OidcClaimsService {

    Map<String, Object> claimsFor(User user, Set<OidcScope> scopes);
}
