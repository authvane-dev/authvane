package dev.authvane.core.schema;

import static org.junit.jupiter.api.Assertions.assertThrows;

import dev.authvane.core.model.App;
import dev.authvane.core.model.AppStatus;
import dev.authvane.core.model.Client;
import dev.authvane.core.model.ClientStatus;
import dev.authvane.core.model.ClientType;
import dev.authvane.core.model.Permission;
import dev.authvane.core.model.PermissionSource;
import dev.authvane.core.model.PermissionStatus;
import dev.authvane.core.model.RoleTemplate;
import dev.authvane.core.model.RoleTemplatePermission;
import dev.authvane.core.repository.AppRepository;
import dev.authvane.core.repository.ClientRepository;
import dev.authvane.core.repository.PermissionRepository;
import dev.authvane.core.repository.RoleTemplatePermissionRepository;
import dev.authvane.core.repository.RoleTemplateRepository;
import dev.authvane.core.support.IntegrationTest;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

@IntegrationTest
class ClientPermissionSchemaTest {

    @Autowired private AppRepository appRepository;

    @Autowired private ClientRepository clientRepository;

    @Autowired private PermissionRepository permissionRepository;

    @Autowired private RoleTemplateRepository roleTemplateRepository;

    @Autowired private RoleTemplatePermissionRepository roleTemplatePermissionRepository;

    @Test
    @DisplayName(
            "PUBLIC client cannot have clientSecretHash, CONFIDENTIAL client must have clientSecretHash")
    void testClientSecretMatchesTypeConstraint() {
        App app =
                appRepository.save(
                        App.builder()
                                .slug("client-app-" + UUID.randomUUID())
                                .name("Client App")
                                .status(AppStatus.ACTIVE)
                                .build());

        // PUBLIC with secret -> FAILS
        assertThrows(
                DataIntegrityViolationException.class,
                () -> {
                    clientRepository.saveAndFlush(
                            Client.builder()
                                    .app(app)
                                    .clientId("pub-" + UUID.randomUUID())
                                    .clientType(ClientType.PUBLIC)
                                    .clientSecretHash("some-secret-hash")
                                    .name("Public Client Invalid")
                                    .status(ClientStatus.ACTIVE)
                                    .build());
                });

        // CONFIDENTIAL without secret -> FAILS
        assertThrows(
                DataIntegrityViolationException.class,
                () -> {
                    clientRepository.saveAndFlush(
                            Client.builder()
                                    .app(app)
                                    .clientId("conf-" + UUID.randomUUID())
                                    .clientType(ClientType.CONFIDENTIAL)
                                    .clientSecretHash(null)
                                    .name("Confidential Client Invalid")
                                    .status(ClientStatus.ACTIVE)
                                    .build());
                });
    }

    @Test
    @DisplayName("Cannot add two permissions with the same name in the same app")
    void cannotAddTwoPermissionsWithSameNameInSameApp() {
        App app =
                appRepository.save(
                        App.builder()
                                .slug("perm-app-" + UUID.randomUUID())
                                .name("Perm App")
                                .status(AppStatus.ACTIVE)
                                .build());

        permissionRepository.saveAndFlush(
                Permission.builder()
                        .app(app)
                        .name("users.read")
                        .groupName("users")
                        .source(PermissionSource.MANUAL)
                        .status(PermissionStatus.ACTIVE)
                        .build());

        assertThrows(
                DataIntegrityViolationException.class,
                () -> {
                    permissionRepository.saveAndFlush(
                            Permission.builder()
                                    .app(app)
                                    .name("users.read")
                                    .groupName("users")
                                    .source(PermissionSource.MANUAL)
                                    .status(PermissionStatus.ACTIVE)
                                    .build());
                });
    }

    @Test
    @DisplayName("Cannot bind a permission from another app to a role template")
    void cannotBindPermissionFromDifferentAppToRoleTemplate() {
        App app1 =
                appRepository.save(
                        App.builder()
                                .slug("app-1-" + UUID.randomUUID())
                                .name("App One")
                                .status(AppStatus.ACTIVE)
                                .build());

        App app2 =
                appRepository.save(
                        App.builder()
                                .slug("app-2-" + UUID.randomUUID())
                                .name("App Two")
                                .status(AppStatus.ACTIVE)
                                .build());

        RoleTemplate template1 =
                roleTemplateRepository.saveAndFlush(
                        RoleTemplate.builder().app(app1).name("Admin Template").build());

        Permission perm2 =
                permissionRepository.saveAndFlush(
                        Permission.builder()
                                .app(app2)
                                .name("app2.action")
                                .groupName("app2")
                                .source(PermissionSource.MANUAL)
                                .status(PermissionStatus.ACTIVE)
                                .build());

        assertThrows(
                DataIntegrityViolationException.class,
                () -> {
                    roleTemplatePermissionRepository.saveAndFlush(
                            new RoleTemplatePermission(template1, perm2, app1));
                });
    }

    @Test
    @DisplayName("Cannot delete a permission that is assigned to a role template (FK RESTRICT)")
    void cannotDeletePermissionAssignedToRoleTemplate() {
        App app =
                appRepository.save(
                        App.builder()
                                .slug("tmpl-app-" + UUID.randomUUID())
                                .name("Template App")
                                .status(AppStatus.ACTIVE)
                                .build());

        RoleTemplate template =
                roleTemplateRepository.saveAndFlush(
                        RoleTemplate.builder().app(app).name("Viewer Template").build());

        Permission perm =
                permissionRepository.saveAndFlush(
                        Permission.builder()
                                .app(app)
                                .name("viewer.read")
                                .groupName("viewer")
                                .source(PermissionSource.MANUAL)
                                .status(PermissionStatus.ACTIVE)
                                .build());

        roleTemplatePermissionRepository.saveAndFlush(
                new RoleTemplatePermission(template, perm, app));

        assertThrows(
                DataIntegrityViolationException.class,
                () -> {
                    permissionRepository.delete(perm);
                    permissionRepository.flush();
                });
    }
}
