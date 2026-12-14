package com.authvane.core.service;

import com.authvane.core.model.App;
import com.authvane.core.model.Client;
import com.authvane.core.model.User;
import java.util.Optional;

/** Issues RS256-signed OpenID Connect ID tokens for authenticated app users. */
public interface IdTokenIssuerService {

    Optional<String> issue(User user, App app, Client client, OidcSession session);
}
