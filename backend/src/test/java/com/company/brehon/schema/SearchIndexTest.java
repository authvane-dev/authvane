package com.company.brehon.schema;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.company.brehon.support.IntegrationTest;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

@IntegrationTest
class SearchIndexTest {

    @Autowired private JdbcTemplate jdbcTemplate;

    @Test
    @Transactional
    @DisplayName("Users email search should use idx_users_email_trgm gin index")
    void testUsersEmailTrgmIndex() {
        jdbcTemplate.execute("SET LOCAL enable_seqscan = off");
        List<Map<String, Object>> plan =
                jdbcTemplate.queryForList(
                        "EXPLAIN SELECT id FROM users WHERE lower(email) LIKE '%kaan%'");
        String explainOutput = plan.toString();
        assertTrue(
                explainOutput.contains("idx_users_email_trgm"),
                () -> "Expected plan to contain idx_users_email_trgm, got: " + explainOutput);
    }

    @Test
    @Transactional
    @DisplayName("Tenants name search should use idx_tenants_name_trgm gin index")
    void testTenantsNameTrgmIndex() {
        jdbcTemplate.execute("SET LOCAL enable_seqscan = off");
        List<Map<String, Object>> plan =
                jdbcTemplate.queryForList(
                        "EXPLAIN SELECT id FROM tenants WHERE lower(name) LIKE '%acme%'");
        String explainOutput = plan.toString();
        assertTrue(
                explainOutput.contains("idx_tenants_name_trgm"),
                () -> "Expected plan to contain idx_tenants_name_trgm, got: " + explainOutput);
    }
}
