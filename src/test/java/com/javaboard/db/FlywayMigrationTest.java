package com.javaboard.db;

import com.javaboard.dto.board.ArticleSearch;
import com.javaboard.support.SessionStoreCheck;
import jakarta.persistence.EntityManagerFactory;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.session.jdbc.JdbcIndexedSessionRepository;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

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

    /**
     * The other tests run on a schema made from the entities, so a unique key only the migrations have is not there to
     * refuse a second row, and one only the entities have protects nothing in production.
     */
    @Test
    void theEntitiesDeclareTheUniqueKeysTheMigrationsMake() {
        var migrated = new TreeSet<String>();
        jdbcTemplate.query("""
                select lower(i.table_name) as t, i.index_name as i, lower(c.column_name) as c
                from information_schema.indexes i join information_schema.index_columns c
                  on c.index_schema = i.index_schema and c.index_name = i.index_name and c.table_name = i.table_name
                where lower(i.index_schema) = 'public' and i.index_type_name = 'UNIQUE INDEX'
                """, row -> {
            keys.computeIfAbsent(row.getString("t") + "|" + row.getString("i"), key -> new TreeSet<>()).add(row.getString("c"));
        });
        keys.forEach((key, columns) -> migrated.add(key.substring(0, key.indexOf('|')) + columns));
        var declared = new TreeSet<String>();
        var tables = new TreeSet<String>();
        entityManagerFactory.getMetamodel().getEntities().forEach(entity -> UniqueKeys.of(entity.getJavaType(), tables, declared));
        // Not of an entity, or the primary key with its partition column.
        migrated.removeIf(key -> !tables.contains(key.substring(0, key.indexOf('['))) || key.endsWith("[board_id, id]"));
        assertThat(declared).isEqualTo(migrated);
    }

    private final Map<String, TreeSet<String>> keys = new TreeMap<>();

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    /** V169: the pins of the sidebar go with the group or the administrator; the entities' schema has no foreign keys. */
    @Test
    void v169PinsGoWithTheirGroupOrAdministrator() {
        for (var name : java.util.List.of("pin-a", "pin-b")) {
            jdbcTemplate.update("insert into users (username, password_hash, created_at, updated_at) "
                    + "values (?, 'x', '2026-01-01 00:00:00', '2026-01-01 00:00:00')", name);
            jdbcTemplate.update("insert into admin_users (user_id, admin_role, is_active, appointed, created_at, updated_at) "
                    + "select id, 'ADMIN', true, false, '2026-01-01 00:00:00', '2026-01-01 00:00:00' from users where username = ?", name);
            jdbcTemplate.update("insert into admin_menu_groups (name, sort_order, created_at, updated_at) "
                    + "values (?, 900, '2026-01-01 00:00:00', '2026-01-01 00:00:00')", name);
        }
        jdbcTemplate.update("insert into admin_menu_pins (admin_user_id, group_id) select a.id, g.id from admin_users a "
                + "join users u on u.id = a.user_id cross join admin_menu_groups g where u.username like 'pin-%' and g.name like 'pin-%'");
        assertThat(pins()).isEqualTo(4);
        jdbcTemplate.update("delete from admin_menu_groups where name = 'pin-a'");
        assertThat(pins()).isEqualTo(2);
        jdbcTemplate.update("delete from admin_users where user_id = (select id from users where username = 'pin-a')");
        assertThat(pins()).isEqualTo(1);
        jdbcTemplate.update("delete from admin_menu_groups where name = 'pin-b'");
        jdbcTemplate.update("delete from admin_users where user_id = (select id from users where username = 'pin-b')");
        jdbcTemplate.update("delete from users where username like 'pin-%'");
        assertThat(pins()).isZero();
    }

    private int pins() {
        return jdbcTemplate.queryForObject("select count(*) from admin_menu_pins", Integer.class);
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
}
