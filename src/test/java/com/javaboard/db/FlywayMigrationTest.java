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
import org.springframework.transaction.annotation.Transactional;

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

    /** Every board search field can be logged (a new ArticleSearch.Field needs a migration widening the check). */
    /** V121 again on a site that still has the old key: the number an administrator chose stays. */
    @Test
    @Transactional // the settings are put back as the migrations left them
    void v121RenamesTheDailyMailLimitAndKeepsItsNumber() {
        jdbcTemplate.update("delete from site_settings where setting_key = 'mail.daily_alert'");
        jdbcTemplate.update("insert into site_settings (setting_key, setting_value, value_type, updated_at) "
                + "values ('mail.daily_limit', '900', 'NUMBER', '2026-01-01 00:00:00')");
        new org.springframework.jdbc.datasource.init.ResourceDatabasePopulator(false, false, "UTF-8",
                new org.springframework.core.io.ClassPathResource("db/migration/V121__Mail_daily_alert.sql"))
                .execute(java.util.Objects.requireNonNull(jdbcTemplate.getDataSource()));
        assertThat(jdbcTemplate.queryForList("select setting_value from site_settings where setting_key = 'mail.daily_alert'",
                String.class)).containsExactly("900");
    }

    /** V215 on a site whose limit of one file was changed: the web editor's pictures start with that limit. */
    @Test
    void v215StartsTheEditorsPictureSizeWithTheSitesFileLimit() {
        var site = new org.springframework.jdbc.datasource.DriverManagerDataSource(
                "jdbc:h2:mem:editor_picture_size;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1");
        var before = org.flywaydb.core.Flyway.configure().dataSource(site).locations("classpath:db/migration");
        before.target("214").load().migrate();
        var jdbc = new org.springframework.jdbc.core.JdbcTemplate(site);
        for (var setting : List.of(List.of("attachment.max_file_mb", "45", "NUMBER"), List.of("editor.features", "bold", "TEXT"))) {
            jdbc.update("insert into site_settings (setting_key, setting_value, value_type, updated_at) "
                    + "values (?, ?, ?, '2026-01-01 00:00:00')", setting.toArray());
        }
        org.flywaydb.core.Flyway.configure().dataSource(site).locations("classpath:db/migration").target("215").load().migrate();
        assertThat(jdbc.queryForList("select setting_value from site_settings where setting_key = 'editor.image_max_mb'",
                String.class)).containsExactly("45");
        jdbc.execute("SHUTDOWN");
    }

    /** V126 again on a site with stored periods: old defaults and what is under the new minimums move, others stay. */
    @Test
    @Transactional // the settings are put back as the migrations left them
    void v126MovesTheOldLogPeriodsAndKeepsTheChosenOnes() {
        var before = java.util.Map.of("log.access_retention_months", "12", "log.audit_retention_months", "3",
                "log.point_retention_months", "18", "log.slow_query_retention_months", "6",
                "log.search_retention_months", "2", "log.admin_retention_months", "24");
        var keys = String.join("','", before.keySet());
        jdbcTemplate.update("delete from site_settings where setting_key in ('" + keys + "')");
        before.forEach((key, months) -> jdbcTemplate.update("insert into site_settings (setting_key, setting_value, "
                + "value_type, updated_at) values (?, ?, 'NUMBER', '2026-01-01 00:00:00')", key, months));
        new org.springframework.jdbc.datasource.init.ResourceDatabasePopulator(false, false, "UTF-8",
                new org.springframework.core.io.ClassPathResource("db/migration/V126__Log_retention_24_months.sql"))
                .execute(java.util.Objects.requireNonNull(jdbcTemplate.getDataSource()));
        var after = new TreeMap<String, String>();
        jdbcTemplate.query("select setting_key, setting_value from site_settings where setting_key in ('" + keys + "')",
                row -> { after.put(row.getString(1), row.getString(2)); });
        assertThat(after).containsExactlyInAnyOrderEntriesOf(java.util.Map.of("log.access_retention_months", "24",
                "log.audit_retention_months", "12", "log.point_retention_months", "18",
                "log.slow_query_retention_months", "24", "log.search_retention_months", "3",
                "log.admin_retention_months", "36"));
    }

    /** V134 again on a site whose collection managers were administrators: who had only that menu is a member again. */
    @Test
    void v134MakesCollectionManagersMembersAgain() {
        var users = java.util.List.of("fly-only", "fly-more", "fly-registered");
        for (var name : users) {
            jdbcTemplate.update("insert into users (username, password_hash, created_at, updated_at) "
                    + "values (?, 'x', '2026-01-01 00:00:00', '2026-01-01 00:00:00')", name);
            jdbcTemplate.update("insert into admin_users (user_id, admin_role, is_active, appointed, created_at, updated_at) "
                    + "select id, 'ADMIN', true, ?, '2026-01-01 00:00:00', '2026-01-01 00:00:00' from users where username = ?",
                    !name.equals("fly-registered"), name);
            grantMenu(name, "my-collection");
        }
        grantMenu("fly-more", "boards");
        new org.springframework.jdbc.datasource.init.ResourceDatabasePopulator(false, false, "UTF-8",
                new org.springframework.core.io.ClassPathResource("db/migration/V134__Site_collection_managers_are_members.sql"))
                .execute(java.util.Objects.requireNonNull(jdbcTemplate.getDataSource()));
        assertThat(jdbcTemplate.queryForList("select u.username from admin_users a join users u on u.id = a.user_id "
                + "where a.is_active = true and u.username like 'fly-%' order by u.username", String.class))
                .containsExactly("fly-more", "fly-registered");
        assertThat(jdbcTemplate.queryForList("select resource_key from acl_policies where resource_key in ('my-collection', 'boards') "
                + "and subject_key in (select cast(a.id as varchar(20)) from admin_users a join users u on u.id = a.user_id "
                + "where u.username like 'fly-%')", String.class)).containsExactly("boards");
        jdbcTemplate.update("delete from acl_policies where subject_type = 'ADMIN' and subject_key in (select cast(a.id as varchar(20)) "
                + "from admin_users a join users u on u.id = a.user_id where u.username like 'fly-%')");
        jdbcTemplate.update("delete from admin_users where user_id in (select id from users where username like 'fly-%')");
        jdbcTemplate.update("delete from users where username like 'fly-%'");
    }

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

    private void grantMenu(String username, String menu) {
        jdbcTemplate.update("insert into acl_policies (resource_type, resource_key, subject_type, subject_key, action, effect, "
                + "created_at) select 'ADMIN_MENU', ?, 'ADMIN', cast(a.id as varchar(20)), 'MANAGE', 'ALLOW', "
                + "'2026-01-01 00:00:00' from admin_users a join users u on u.id = a.user_id where u.username = ?",
                menu, username);
    }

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
