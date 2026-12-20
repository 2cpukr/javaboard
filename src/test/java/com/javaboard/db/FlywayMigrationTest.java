package com.javaboard.db;

import com.javaboard.dto.board.ArticleSearch;
import com.javaboard.support.SessionStoreCheck;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.session.jdbc.JdbcIndexedSessionRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Runs the real Flyway migrations (H2 in PostgreSQL mode, since the other tests use a Hibernate-generated
 * schema) and has Hibernate validate the entities against the result. H2's compatibility mode is not PostgreSQL:
 * syntax or behavior that differs on a real server is covered by the opt-in {@link PostgresFlywayMigrationTest}.
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:flyway-migration-test;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.session.jdbc.initialize-schema=never"
})
class FlywayMigrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private Flyway flyway;

    @Autowired
    private JdbcIndexedSessionRepository sessions;

    @Test
    void migrationsApplyInOrderAndMatchTheEntities() {
        var versions = jdbcTemplate.queryForList(
                "select \"version\" from \"flyway_schema_history\" where \"success\" = true and \"version\" is not null order by \"installed_rank\"", String.class);
        // Every migration on the classpath applied and none failed; later versions need no change here.
        assertThat(flyway.info().pending()).isEmpty();
        assertThat(flyway.info().applied()).allMatch(migration -> migration.getState().isApplied() && !migration.getState().isFailed());
        assertThat(versions).containsSubsequence("1", "2", "5", "6", "7", "8", "9", "10", "11", "12", "13", "14", "15", "16", "17", "18", "19", "20", "21", "22", "23", "24", "25", "27", "28", "29", "31", "32", "33", "34", "36"); // a list, not text
    }

    /** Every board search field can be logged (a new ArticleSearch.Field needs a migration widening the check). */
    @Test
    void v15SearchLogsAcceptEveryBoardSearchFieldAndNothingElse() {
        var insert = "insert into search_logs (board_id, search_field, keyword, is_member, created_at) "
                + "values (1, ?, 'v15', false, '2026-01-01 00:00:00')";
        try {
            for (var field : ArticleSearch.Field.values()) {
                jdbcTemplate.update(insert, field.name());
            }
            jdbcTemplate.update(insert, com.javaboard.service.search.BoardSearchLogs.SITE_FIELD);
            assertThatThrownBy(() -> jdbcTemplate.update(insert, "SENDER"))
                    .isInstanceOf(DataIntegrityViolationException.class);
        } finally {
            jdbcTemplate.update("delete from search_logs where keyword = 'v15'");
        }
    }

    @Test
    void theSessionStoreWorksOnTheMigratedSessionTables() {
        SessionStoreCheck.saveFindExpireAndDelete(sessions);
    }

    @Test
    void v6IndexesAclRulesByWhoTheyAreAboutAndDropsTheDuplicateLookupIndex() {
        var indexes = jdbcTemplate.queryForList(
                "select lower(index_name) from information_schema.indexes where lower(table_name) = 'acl_policies'", String.class);
        assertThat(indexes).contains("idx_acl_subject").doesNotContain("idx_acl_lookup");
    }

    @Test
    void v2AddsANullableLastLoginIpColumnLongEnoughForIpv6() {
        var column = jdbcTemplate.queryForMap("""
                select data_type, character_maximum_length, is_nullable from information_schema.columns
                where table_name = 'users' and column_name = 'last_login_ip'
                """);
        assertThat(column.get("data_type").toString()).containsIgnoringCase("CHARACTER VARYING");
        assertThat(((Number) column.get("character_maximum_length")).intValue()).isEqualTo(45);
        assertThat(column.get("is_nullable")).isEqualTo("YES");

        jdbcTemplate.update("insert into users (username, password_hash, last_login_ip) values ('ipv6-user', 'x', ?)",
                "2001:0db8:85a3:0000:0000:8a2e:0370:7334");
        assertThat(jdbcTemplate.queryForObject("select last_login_ip from users where username = 'ipv6-user'", String.class))
                .isEqualTo("2001:0db8:85a3:0000:0000:8a2e:0370:7334");
    }
}
