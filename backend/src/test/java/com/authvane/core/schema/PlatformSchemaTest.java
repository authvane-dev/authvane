package com.authvane.core.schema;

import static org.junit.jupiter.api.Assertions.assertThrows;

import com.authvane.core.model.App;
import com.authvane.core.model.AppManager;
import com.authvane.core.model.AppManagerStatus;
import com.authvane.core.model.AppMembership;
import com.authvane.core.model.AppMembershipStatus;
import com.authvane.core.model.AppStatus;
import com.authvane.core.model.SigningKey;
import com.authvane.core.model.SigningKeyStatus;
import com.authvane.core.repository.AppManagerRepository;
import com.authvane.core.repository.AppMembershipRepository;
import com.authvane.core.repository.AppRepository;
import com.authvane.core.repository.SigningKeyRepository;
import com.authvane.core.support.IntegrationTest;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

@IntegrationTest
class PlatformSchemaTest {

    @Autowired private AppRepository appRepository;

    @Autowired private AppManagerRepository appManagerRepository;

    @Autowired private AppMembershipRepository appMembershipRepository;

    @Autowired private SigningKeyRepository signingKeyRepository;

    @Test
    @DisplayName("Cannot add a second primary owner to the same app")
    void cannotAddSecondPrimaryOwner() {
        App app =
                appRepository.save(
                        App.builder()
                                .slug("primary-owner-test-" + UUID.randomUUID())
                                .name("Primary Owner Test App")
                                .status(AppStatus.ACTIVE)
                                .build());

        AppManager m1 =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("m1-" + UUID.randomUUID() + "@example.com")
                                .firstName("John")
                                .lastName("Doe")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        AppManager m2 =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("m2-" + UUID.randomUUID() + "@example.com")
                                .firstName("Jane")
                                .lastName("Doe")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        appMembershipRepository.saveAndFlush(
                AppMembership.builder()
                        .app(app)
                        .appManager(m1)
                        .primaryOwner(true)
                        .status(AppMembershipStatus.ACTIVE)
                        .build());

        assertThrows(
                DataIntegrityViolationException.class,
                () -> {
                    appMembershipRepository.saveAndFlush(
                            AppMembership.builder()
                                    .app(app)
                                    .appManager(m2)
                                    .primaryOwner(true)
                                    .status(AppMembershipStatus.ACTIVE)
                                    .build());
                });
    }

    @Test
    @DisplayName("AppManager email uniqueness is case-insensitive (citext)")
    void appManagerEmailUniquenessIsCaseInsensitive() {
        String baseEmail = "unique-" + UUID.randomUUID() + "@test.com";

        appManagerRepository.saveAndFlush(
                AppManager.builder()
                        .email(baseEmail.toUpperCase())
                        .firstName("Case")
                        .lastName("Upper")
                        .status(AppManagerStatus.ACTIVE)
                        .build());

        assertThrows(
                DataIntegrityViolationException.class,
                () -> {
                    appManagerRepository.saveAndFlush(
                            AppManager.builder()
                                    .email(baseEmail.toLowerCase())
                                    .firstName("Case")
                                    .lastName("Lower")
                                    .status(AppManagerStatus.ACTIVE)
                                    .build());
                });
    }

    @Test
    @DisplayName("Cannot add a second ACTIVE signing key to the same app")
    void cannotAddSecondActiveSigningKeyToApp() {
        App app =
                appRepository.save(
                        App.builder()
                                .slug("key-test-" + UUID.randomUUID())
                                .name("Key Test App")
                                .status(AppStatus.ACTIVE)
                                .build());

        signingKeyRepository.saveAndFlush(
                SigningKey.builder()
                        .app(app)
                        .kid("key-1-" + UUID.randomUUID())
                        .algorithm("RS256")
                        .publicKey("pub-1")
                        .privateKeyEncrypted("v2:dummy1")
                        .status(SigningKeyStatus.ACTIVE)
                        .activatedAt(Instant.now())
                        .build());

        assertThrows(
                DataIntegrityViolationException.class,
                () -> {
                    signingKeyRepository.saveAndFlush(
                            SigningKey.builder()
                                    .app(app)
                                    .kid("key-2-" + UUID.randomUUID())
                                    .algorithm("RS256")
                                    .publicKey("pub-2")
                                    .privateKeyEncrypted("v2:dummy2")
                                    .status(SigningKeyStatus.ACTIVE)
                                    .activatedAt(Instant.now())
                                    .build());
                });
    }

    @Test
    @DisplayName("Cannot delete AppManager who has active memberships (FK RESTRICT)")
    void cannotDeleteAppManagerWithMemberships() {
        App app =
                appRepository.save(
                        App.builder()
                                .slug("restrict-app-" + UUID.randomUUID())
                                .name("Restrict App")
                                .status(AppStatus.ACTIVE)
                                .build());

        AppManager manager =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("manager-" + UUID.randomUUID() + "@example.com")
                                .firstName("Test")
                                .lastName("Manager")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        appMembershipRepository.saveAndFlush(
                AppMembership.builder()
                        .app(app)
                        .appManager(manager)
                        .primaryOwner(false)
                        .status(AppMembershipStatus.ACTIVE)
                        .build());

        assertThrows(
                DataIntegrityViolationException.class,
                () -> {
                    appManagerRepository.delete(manager);
                    appManagerRepository.flush();
                });
    }
}
