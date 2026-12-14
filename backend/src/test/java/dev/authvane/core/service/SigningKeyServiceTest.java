package dev.authvane.core.service;

import static org.junit.jupiter.api.Assertions.*;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.JWSSigner;
import com.nimbusds.jose.JWSVerifier;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import dev.authvane.core.model.SigningKey;
import dev.authvane.core.model.SigningKeyStatus;
import dev.authvane.core.repository.SigningKeyRepository;
import dev.authvane.core.support.IntegrationTest;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;

@IntegrationTest
class SigningKeyServiceTest {

    @Autowired private SigningKeyService signingKeyService;

    @Autowired private SigningKeyRepository signingKeyRepository;

    @Autowired private PlatformKeyInitializerService platformKeyInitializer;

    @Test
    @DisplayName("A value signed with the active key is verified by the published public key")
    void testSigningAndVerification() throws Exception {
        RSAKey activeKey = signingKeyService.getActiveSigningKey(null);
        assertNotNull(activeKey);
        assertNotNull(activeKey.toPrivateKey());

        SignedJWT signedJWT =
                new SignedJWT(
                        new JWSHeader.Builder(JWSAlgorithm.RS256)
                                .keyID(activeKey.getKeyID())
                                .build(),
                        new JWTClaimsSet.Builder()
                                .subject("test-subject")
                                .issuer("authvane")
                                .build());

        JWSSigner signer = new RSASSASigner(activeKey.toRSAPrivateKey());
        signedJWT.sign(signer);

        List<RSAKey> publishedKeys = signingKeyService.getPublishedKeys(null);
        RSAKey matchingPubKey =
                publishedKeys.stream()
                        .filter(k -> k.getKeyID().equals(activeKey.getKeyID()))
                        .findFirst()
                        .orElseThrow(
                                () ->
                                        new AssertionError(
                                                "Published keys do not contain kid: "
                                                        + activeKey.getKeyID()));

        assertNull(matchingPubKey.toPrivateKey());

        JWSVerifier verifier = new RSASSAVerifier(matchingPubKey.toRSAPublicKey());
        assertTrue(signedJWT.verify(verifier));
    }

    @Test
    @DisplayName("Database private_key_encrypted does not contain plaintext private key")
    void testPrivateKeyEncryptedInDb() {
        RSAKey activeKey = signingKeyService.getActiveSigningKey(null);
        SigningKey entity = signingKeyRepository.findByKid(activeKey.getKeyID()).orElseThrow();

        assertNotNull(entity.getPrivateKeyEncrypted());
        assertFalse(entity.getPrivateKeyEncrypted().contains("PRIVATE KEY"));
        assertFalse(entity.getPrivateKeyEncrypted().contains("BEGIN"));
    }

    @Test
    @DisplayName(
            "Application startup has exactly one active platform key, and rerun does not duplicate")
    void testSinglePlatformKeyOnStartup() {
        long initialActiveCount =
                signingKeyRepository
                        .findByAppIdIsNullAndStatusIn(List.of(SigningKeyStatus.ACTIVE))
                        .size();
        assertEquals(1, initialActiveCount);

        // Run initializer again
        platformKeyInitializer.run(new DefaultApplicationArguments());

        long afterCount =
                signingKeyRepository
                        .findByAppIdIsNullAndStatusIn(List.of(SigningKeyStatus.ACTIVE))
                        .size();
        assertEquals(1, afterCount);
    }
}
