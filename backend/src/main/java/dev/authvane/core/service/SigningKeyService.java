package dev.authvane.core.service;

import com.nimbusds.jose.jwk.RSAKey;
import dev.authvane.core.model.SigningKey;
import java.util.List;
import java.util.UUID;

public interface SigningKeyService {
    SigningKey createActiveKey(UUID appIdOrNull);

    RSAKey getActiveSigningKey(UUID appIdOrNull);

    List<RSAKey> getPublishedKeys(UUID appIdOrNull);

    List<RSAKey> reloadPublishedKeys(UUID appIdOrNull);

    SigningKey rotate(UUID appIdOrNull);

    void evictCaches(UUID appIdOrNull);
}
