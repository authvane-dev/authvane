package com.authvane.spring.connector.sample;

import static org.assertj.core.api.Assertions.assertThat;

import com.authvane.spring.connector.catalog.PermissionCatalog;
import com.authvane.spring.connector.catalog.PermissionCatalogHolder;
import com.authvane.spring.connector.catalog.PermissionDefinition;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = {
        "authvane.connector.base-url=http://127.0.0.1:1",
        "authvane.connector.app-slug=acme",
        "authvane.connector.client-id=test",
        "authvane.connector.client-secret=test",
        "authvane.connector.permission-sync.enabled=false"
})
class SampleServiceApplicationTests {

    @Autowired
    private PermissionCatalogHolder catalogHolder;

    @Test
    void contextLoads() {
        assertThat(catalogHolder).isNotNull();
    }

    @Test
    void catalogContainsAllSevenPermissions() {
        PermissionCatalog catalog = catalogHolder.catalog();
        assertThat(catalog.names()).containsExactlyInAnyOrder(
                "invoice:read",
                "invoice:export",
                "invoice:create",
                "invoice:delete",
                "invoice:approve",
                "invoice:approve-large",
                "report:read"
        );
    }

    @Test
    void declaredAndClassLevelPermissionsProperlyConfigured() {
        PermissionCatalog catalog = catalogHolder.catalog();

        PermissionDefinition approveLarge = catalog.permissions().stream()
                .filter(p -> p.name().equals("invoice:approve-large"))
                .findFirst()
                .orElseThrow();
        assertThat(approveLarge.endpoints()).isEmpty();

        PermissionDefinition reportRead = catalog.permissions().stream()
                .filter(p -> p.name().equals("report:read"))
                .findFirst()
                .orElseThrow();
        assertThat(reportRead.group()).isEqualTo("Reports");
    }
}
