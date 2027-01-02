package com.javaboard.db;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.domain.member.User;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.service.board.BoardCreatedEvent;
import com.javaboard.service.board.BoardDeletingEvent;
import com.javaboard.dto.partition.PartitionTableView;
import com.javaboard.service.partition.BoardPartitions;
import com.javaboard.service.partition.PartitionAdminService;
import com.javaboard.service.point.PointHistoryPartitionGuard;
import com.javaboard.service.partition.MonthlyPartitions;
import com.javaboard.service.partition.PartitionedTable;
import com.javaboard.support.SessionStoreCheck;
import com.javaboard.support.StoredTimeCheck;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.session.jdbc.JdbcIndexedSessionRepository;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Runs the Flyway migrations on a real PostgreSQL and has Hibernate validate the entities against the result,
 * complementing {@link FlywayMigrationTest} (H2 in PostgreSQL mode). Opt-in, because the regular test run must
 * not need a database server: set {@code JAVABOARD_PG_TEST_URL} (plus {@code JAVABOARD_PG_TEST_USERNAME} and
 * {@code JAVABOARD_PG_TEST_PASSWORD}) to a database where the user may create schemas. Everything happens in a
 * throwaway schema with a random name that is dropped afterwards, so existing tables are not touched.
 * A schema left behind by an interrupted run is named {@code javaboard_migration_test_*} and can be dropped by hand.
 */
@EnabledIfEnvironmentVariable(named = "JAVABOARD_PG_TEST_URL", matches = ".+")
@SpringBootTest(properties = {
        "spring.flyway.enabled=true",
        "spring.flyway.create-schemas=true",
        "spring.jpa.hibernate.ddl-auto=validate",
        // A zone far from the JVM's, so the stored-time check sees whether the storage zone is applied.
        "javaboard.storage.time-zone=Pacific/Kiritimati"
})
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PostgresFlywayMigrationTest {

    /** A new schema per run, so an interrupted earlier run or a parallel one can never be mistaken for this one. */
    static final String SCHEMA = PostgresTestSchema.name();

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private Flyway flyway;

    @Autowired
    private JdbcIndexedSessionRepository sessions;

    @Autowired
    private UserRepository users;

    @Autowired
    private BoardPartitions boardPartitions;

    @Autowired
    private MonthlyPartitions monthlyPartitions;

    @Autowired
    private StorageTimeZone storageTimeZone;

    @Autowired
    private PartitionAdminService partitionAdmin;

    @Autowired
    private PointHistoryPartitionGuard pointGuard;

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        PostgresTestSchema.register(registry, SCHEMA);
    }

    @AfterAll
    void dropSchema() {
        PostgresTestSchema.drop(jdbcTemplate, SCHEMA);
    }

    @Test
    void timestampsAreStoredAsWallTimeOfTheStorageTimeZone() {
        StoredTimeCheck.storesWallTimeIn(ZoneId.of("Pacific/Kiritimati"), users, jdbcTemplate, "pg-storage-zone-user");
    }

    @Test
    void theSessionStoreWorksOnTheMigratedSessionTables() {
        SessionStoreCheck.saveFindExpireAndDelete(sessions);
    }

    @Test
    void migrationsApplyOnPostgresqlAndMatchTheEntities() {
        assertThat(jdbcTemplate.queryForObject("select current_schema()", String.class)).isEqualTo(SCHEMA);
        var versions = jdbcTemplate.queryForList(
                "select version from flyway_schema_history where success and version is not null order by installed_rank", String.class);
        // Every migration on the classpath applied and none failed; later versions need no change here.
        assertThat(flyway.info().pending()).isEmpty();
        assertThat(flyway.info().applied()).allMatch(migration -> migration.getState().isApplied() && !migration.getState().isFailed());
        assertThat(versions).containsSubsequence("1", "2"); // a list, not text

        var column = jdbcTemplate.queryForMap("""
                select data_type, character_maximum_length, is_nullable from information_schema.columns
                where table_schema = ? and table_name = 'users' and column_name = 'last_login_ip'
                """, SCHEMA);
        assertThat(column.get("data_type")).isEqualTo("character varying");
        assertThat(((Number) column.get("character_maximum_length")).intValue()).isEqualTo(45);
        assertThat(column.get("is_nullable")).isEqualTo("YES");

        var aclIndexes = jdbcTemplate.queryForList(
                "select indexname from pg_indexes where schemaname = ? and tablename = 'acl_policies'", String.class, SCHEMA);
        assertThat(aclIndexes).as("V6").contains("idx_acl_subject").doesNotContain("idx_acl_lookup");
        assertThat(jdbcTemplate.queryForList("select distinct conname from pg_constraint c join pg_namespace n on n.oid = c.connamespace "
                + "where n.nspname = ? and conname like 'ck_acl_%'", String.class, SCHEMA))
                .as("V7").containsExactlyInAnyOrder("ck_acl_subject_type", "ck_acl_action", "ck_acl_effect");
        assertThat(jdbcTemplate.queryForObject("select pg_get_constraintdef(c.oid) from pg_constraint c join pg_namespace n "
                + "on n.oid = c.connamespace where n.nspname = ? and conname = 'ck_acl_action'", String.class, SCHEMA))
                .as("V8 allows REPLY and COMMENT").contains("REPLY", "COMMENT");
        assertThat(jdbcTemplate.queryForList("select table_name from information_schema.tables where table_schema = ? "
                + "and table_name like 'board%' and table_name not like '%audit_logs%'", String.class, SCHEMA)).as("V8, V17, V29, V119, V196")
                .containsExactlyInAnyOrder("board_groups", "boards", "board_reports", "board_point_settings", "board_categories", "board_list_choices");
        assertThat(jdbcTemplate.queryForList("select table_name from information_schema.tables where table_schema = ? "
                + "and table_name like 'poll%'", String.class, SCHEMA)).as("V20")
                .containsExactlyInAnyOrder("polls", "poll_options", "poll_votes", "poll_vote_options");
        assertThat(jdbcTemplate.queryForList("select distinct conname from pg_constraint c join pg_namespace n on n.oid = c.connamespace "
                + "where n.nspname = ? and conname = 'uk_user_agent_daily_stats'", String.class, SCHEMA)).as("V21").hasSize(1);
        assertThat(jdbcTemplate.queryForList("select distinct conname from pg_constraint c join pg_namespace n on n.oid = c.connamespace "
                + "where n.nspname = ? and conname in ('ck_boards_attachment_position', 'ck_boards_attachment_limits', "
                + "'uk_article_attachments_stored', 'ck_article_attachments_image', 'ck_attachment_downloads_type', "
                + "'fk_attachment_downloads_user')", String.class, SCHEMA)).as("V22").hasSize(6);
        assertThat(jdbcTemplate.queryForList("select distinct conname from pg_constraint c join pg_namespace n on n.oid = c.connamespace "
                + "where n.nspname = ? and conname in ('ck_boards_content_editor', "
                + "'ck_articles_content_format', 'fk_editor_images_board', 'fk_editor_images_article', "
                + "'fk_editor_images_uploader', 'uk_editor_images_stored', 'ck_editor_images_type')", String.class, SCHEMA))
                .as("V23").hasSize(7);
        assertThat(jdbcTemplate.queryForList("select distinct conname from pg_constraint c join pg_namespace n on n.oid = c.connamespace "
                + "where n.nspname = ? and conname = 'ck_boards_new_mark_hours'", String.class, SCHEMA)).as("V24").hasSize(1);
        assertThat(constraint("fk_site_settings_group")).as("V27")
                .isEqualTo("FOREIGN KEY (group_id) REFERENCES site_setting_groups(id)");
        assertThat(constraint("uk_site_setting_groups_name")).as("V27").isEqualTo("UNIQUE (name)");
        assertThat(jdbcTemplate.queryForList("select indexname from pg_indexes where schemaname = ? and tablename = 'site_settings'",
                String.class, SCHEMA)).as("V27").contains("idx_site_settings_group");
        assertThat(constraint("fk_admin_menu_positions_group")).as("V28")
                .isEqualTo("FOREIGN KEY (group_id) REFERENCES admin_menu_groups(id)");
        assertThat(constraint("uk_admin_menu_groups_name")).as("V28").isEqualTo("UNIQUE (name)");
        assertThat(jdbcTemplate.queryForList("select indexname from pg_indexes where schemaname = ? "
                + "and tablename = 'admin_menu_positions'", String.class, SCHEMA)).as("V28")
                .contains("idx_admin_menu_positions_group");
        assertThat(jdbcTemplate.queryForList("select indexname from pg_indexes where schemaname = ? and tablename = 'articles'",
                String.class, SCHEMA)).as("V9, V70, V155").contains("idx_articles_order", "idx_articles_category_order", "idx_articles_plain_list", "idx_articles_author",
                "idx_articles_recent").doesNotContain("idx_articles_notice", "idx_articles_list", "idx_articles_category");
        assertThat(jdbcTemplate.queryForList("select indexname from pg_indexes where schemaname = ? "
                + "and tablename = 'article_comments'", String.class, SCHEMA)).as("V10")
                .contains("idx_article_comments_article", "idx_article_comments_parent", "idx_article_comments_author");
        assertThat(jdbcTemplate.queryForList("select indexname from pg_indexes where schemaname = ? "
                + "and tablename like '%audit_logs'", String.class, SCHEMA)).as("V11")
                .contains("idx_admin_audit_logs_user", "idx_admin_audit_logs_created", "idx_member_audit_logs_user",
                        "idx_board_audit_logs_board", "idx_security_audit_logs_success")
                // The primary key keeps PostgreSQL's generated name admin_access_logs_pkey (the name differs per database).
                .doesNotContain("idx_admin_access_logs_user_created", "idx_admin_access_logs_created");
        assertThat(jdbcTemplate.queryForList("select table_name from information_schema.tables where table_schema = ? "
                + "and table_name like '%_logs'", String.class, SCHEMA)).as("V11").contains("admin_audit_logs",
                "member_audit_logs", "board_audit_logs", "security_audit_logs").doesNotContain("admin_access_logs");
        assertThat(jdbcTemplate.queryForList("select indexname from pg_indexes where schemaname = ? "
                + "and tablename like 'banner%'", String.class, SCHEMA)).as("V12")
                .contains("uq_banner_groups_code", "pk_banner_group_slots", "pk_banner_group_banners",
                        "idx_banner_group_banners_group", "pk_banner_daily_stats",
                        "idx_banner_daily_stats_date");
        assertThat(jdbcTemplate.queryForList("select constraint_name from information_schema.table_constraints "
                + "where table_schema = ? and table_name like 'banner%' and constraint_type in ('CHECK', 'FOREIGN KEY')",
                String.class, SCHEMA)).as("V12").contains("ck_banners_type", "ck_banners_device", "fk_banner_group_banners_banner",
                        "fk_banner_group_banners_group");
        assertThat(jdbcTemplate.queryForList("select indexname from pg_indexes where schemaname = ? "
                + "and tablename like 'message%'", String.class, SCHEMA)).as("V13")
                .contains("idx_messages_receiver", "idx_messages_sender", "pk_message_blocks", "idx_message_blocks_blocked");
        assertThat(jdbcTemplate.queryForList("select constraint_name from information_schema.table_constraints "
                + "where table_schema = ? and table_name like 'message%' and constraint_type in ('CHECK', 'FOREIGN KEY')",
                String.class, SCHEMA)).as("V13").contains("fk_messages_sender", "fk_messages_receiver",
                "fk_message_blocks_blocker", "fk_message_blocks_blocked", "ck_message_blocks_not_self");
        assertThat(jdbcTemplate.queryForList("select indexname from pg_indexes where schemaname = ? "
                + "and tablename = 'current_visitors'", String.class, SCHEMA)).as("V14")
                .contains("pk_current_visitors", "idx_current_visitors_last_seen");
    }

    @Test
    void v29AddsPointsV30PartitionsTheirHistoryAndV31IndexesWritingLimits() {
        assertThat(constraint("point_histories_pkey")).as("V30").isEqualTo("PRIMARY KEY (id, created_at)");
        assertThat(constraint("fk_point_histories_user")).as("V30")
                .isEqualTo("FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE");
        assertThat(constraint("pk_point_once")).as("V29").isEqualTo("PRIMARY KEY (user_id, ref_type, ref_id, ref_action)");
        assertThat(constraint("fk_board_point_settings_board")).as("V29")
                .isEqualTo("FOREIGN KEY (board_id) REFERENCES boards(id)");
        assertThat(constraint("ck_notifications_type")).as("V29").contains("'POINT'");
        assertThat(jdbcTemplate.queryForList("select indexname from pg_indexes where schemaname = ? "
                + "and tablename = 'point_histories'", String.class, SCHEMA)).contains("idx_point_histories_user_created",
                "idx_point_histories_ref_lookup", "idx_point_histories_expire_lookup", "idx_point_histories_board",
                "idx_point_histories_created");
        assertThat(jdbcTemplate.queryForList("select indexname from pg_indexes where schemaname = ? "
                + "and tablename = 'board_audit_logs'", String.class, SCHEMA)).as("V31")
                .contains("idx_board_audit_logs_user_action", "idx_board_audit_logs_ip_action");
        var month = YearMonth.now(storageTimeZone.zone());
        for (var ahead : new int[]{0, MonthlyPartitions.MONTHS_AHEAD}) {
            assertThat(exists(MonthlyPartitions.partition(new PartitionedTable("point_histories", "created_at", false),
                    month.plusMonths(ahead)))).as("month +" + ahead).isTrue();
        }
        jdbcTemplate.update("insert into users (username, password_hash) values ('pg-point', 'x')");
        jdbcTemplate.update("insert into point_histories (user_id, entry_type, delta_points, balance_after, description, "
                + "created_at) select id, 'EARN', 5, 5, '시험', LOCALTIMESTAMP from users where username = 'pg-point'");
        assertThat(jdbcTemplate.queryForObject("select count(*) from point_histories", Integer.class)).isEqualTo(1);
    }

    @Test
    void v32AddsMemberLevelsAndLevelRules() {
        assertThat(constraint("pk_member_levels")).as("V32").isEqualTo("PRIMARY KEY (level_no)");
        assertThat(constraint("ck_member_levels_level")).as("V32").contains("level_no >= 1", "level_no <= 100");
        assertThat(constraint("ck_users_member_level")).as("V32").contains("member_level >= 1", "member_level <= 100");
        assertThat(constraint("ck_acl_subject_type")).as("V32").contains("'LEVEL'").doesNotContain("'EVERYONE'");
        assertThat(constraint("ck_acl_action")).as("V32").contains("'LIST'");
        jdbcTemplate.update("insert into users (username, password_hash) values ('pg-level', 'x')");
        assertThat(jdbcTemplate.queryForObject("select member_level from users where username = 'pg-level'",
                Integer.class)).isEqualTo(2);
    }

    @Test
    void v33AndV36GiveEveryBoardTheBasicSkins() {
        for (var column : new String[]{"skin", "latest_skin"}) {
            assertThat(jdbcTemplate.queryForObject("select column_default from information_schema.columns "
                    + "where table_schema = current_schema() and table_name = 'boards' and column_name = ?", String.class,
                    column)).as(column).contains("'basic'");
        }
    }

    @Test
    void v42CountsSearchResultsAndOldMonthsCanBeListedAndDropped() {
        assertThat(jdbcTemplate.queryForList("select data_type || ':' || is_nullable from information_schema.columns "
                + "where table_schema = ? and table_name = 'search_logs' and column_name = 'result_count'", String.class, SCHEMA))
                .containsExactly("integer:YES");
        assertThat(constraint("ck_search_logs_result_count")).isEqualTo("CHECK (((result_count IS NULL) OR (result_count >= 0)))");

        // A month long before the ones the migrations made, in two tables partitioned by month.
        var old = YearMonth.now(storageTimeZone.zone()).minusMonths(30);
        var searchLogs = new PartitionedTable("search_logs", "created_at", false);
        var points = new PartitionedTable("point_histories", "created_at", false);
        for (var table : List.of(searchLogs, points)) {
            jdbcTemplate.execute("CREATE TABLE " + MonthlyPartitions.partition(table, old) + " PARTITION OF " + table.name()
                    + " FOR VALUES FROM ('" + old.atDay(1) + "') TO ('" + old.plusMonths(1).atDay(1) + "')");
        }
        jdbcTemplate.update("INSERT INTO search_logs (board_id, search_field, keyword, is_member, result_count, created_at) "
                + "VALUES (0, 'SITE', '오래된 검색', false, 0, ?)", old.atDay(3).atStartOfDay());
        var member = users.save(new User("partition-points", "{noop}x"));
        jdbcTemplate.update("INSERT INTO point_histories (user_id, entry_type, delta_points, balance_after, description, "
                + "remaining_points, created_at) VALUES (?, 'ADJUST', 10, 10, '오래된 지급', 10, ?)", member.getId(),
                old.atDay(3).atStartOfDay());

        var oldSearches = MonthlyPartitions.partition(searchLogs, old);
        var oldPoints = MonthlyPartitions.partition(points, old);
        var listed = partitionAdmin.tables();
        assertThat(listed).extracting(PartitionTableView::name).contains("articles", "search_logs", "point_histories");
        var searchPartition = listed.stream().filter(table -> table.name().equals("search_logs")).findFirst().orElseThrow()
                .partitions().stream().filter(partition -> partition.name().equals(oldSearches)).findFirst().orElseThrow();
        assertThat(searchPartition.deletable()).isTrue();
        assertThat(searchPartition.state()).isEqualTo("지난 달");
        var pointPartition = listed.stream().filter(table -> table.name().equals("point_histories")).findFirst().orElseThrow()
                .partitions().stream().filter(partition -> partition.name().equals(oldPoints)).findFirst().orElseThrow();
        assertThat(pointPartition.refusal()).isEqualTo(PointHistoryPartitionGuard.REFUSED);
        assertThat(pointPartition.deletable()).isFalse();
        assertThat(listed.stream().filter(table -> table.name().equals("articles")).findFirst().orElseThrow().partitions())
                .allSatisfy(partition -> assertThat(partition.deletable()).isFalse());

        monthlyPartitions.drop(searchLogs, old);
        assertThat(exists(oldSearches)).isFalse();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM search_logs WHERE keyword = '오래된 검색'", Integer.class)).isZero();

        // Once its points are spent the month may go.
        jdbcTemplate.update("UPDATE point_histories SET remaining_points = 0 WHERE user_id = ?", member.getId());
        assertThat(pointGuard.refusal(points, oldPoints)).isEmpty();
        monthlyPartitions.drop(points, old);
        assertThat(exists(oldPoints)).isFalse();
    }

    @Test
    void v48PartitionsTheErrorRecordsByMonthSoPastMonthsCanBeDropped() {
        var month = YearMonth.now(storageTimeZone.zone());
        var listed = partitionAdmin.tables();
        assertThat(listed).extracting(PartitionTableView::name).contains("error_logs", "not_found_logs");
        assertThat(exists(MonthlyPartitions.partition(new PartitionedTable("error_logs", "created_at", false), month))).isTrue();
        assertThat(exists(MonthlyPartitions.partition(new PartitionedTable("not_found_logs", "seen_on", false), month))).isTrue();
        assertThat(constraint("uq_not_found_logs_ip_day")).isEqualTo("UNIQUE (ip_address, seen_on, status, admin_area)");

        jdbcTemplate.update("INSERT INTO error_logs (status, method, path, exception_type, ip_address, created_at) "
                + "VALUES (500, 'GET', '/v48', 'java.lang.IllegalStateException', '192.0.2.48', ?)",
                month.atDay(2).atStartOfDay());
        jdbcTemplate.update("INSERT INTO not_found_logs (ip_address, seen_on, status, admin_area, hit_count, last_path, first_seen_at, "
                + "last_seen_at) VALUES ('192.0.2.48', ?, 404, FALSE, 3, '/wp-admin', ?, ?)", month.atDay(1),
                month.atDay(2).atStartOfDay(), month.atDay(2).atStartOfDay());
        assertThatThrownBy(() -> jdbcTemplate.update("INSERT INTO not_found_logs (ip_address, seen_on, status, admin_area, hit_count, "
                + "last_path, first_seen_at, last_seen_at) VALUES ('192.0.2.48', ?, 404, FALSE, 1, '/.env', ?, ?)", month.atDay(1),
                month.atDay(3).atStartOfDay(), month.atDay(3).atStartOfDay()))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM error_logs WHERE path = '/v48'", Integer.class)).isOne();
    }

    @Test
    void v206PartitionsTheAttackRecordsByMonth() {
        var month = YearMonth.now(storageTimeZone.zone());
        assertThat(partitionAdmin.tables()).extracting(PartitionTableView::name).contains("attack_logs");
        assertThat(exists(MonthlyPartitions.partition(new PartitionedTable("attack_logs", "seen_on", false), month))).isTrue();
        assertThat(constraint("uq_attack_logs_ip_day")).isEqualTo("UNIQUE (ip_address, seen_on, kind)");
        assertThat(jdbcTemplate.queryForObject("INSERT INTO attack_logs (ip_address, seen_on, kind, hit_count, last_request, first_seen_at, "
                + "last_seen_at) VALUES ('192.0.2.48', ?, 'SQL', 3, '/x', ?, ?) RETURNING id", Long.class, month.atDay(1),
                month.atDay(1).atStartOfDay(), month.atDay(1).atStartOfDay())).isPositive();
    }

    @Test
    void v43KeepsPopularPostsPointingAtPostsOfTheirBoard() {
        assertThat(constraint("ck_boards_popular_minimums"))
                .isEqualTo("CHECK (((popular_min_recommends >= 0) AND (popular_min_views >= 0)))");
        assertThat(constraint("ck_popular_articles_reason")).contains("'RECOMMEND'", "'VIEW'");
        var group = jdbcTemplate.queryForObject("insert into board_groups (code, name, created_at, updated_at) "
                + "values ('pg_popular', 'pg', LOCALTIMESTAMP, LOCALTIMESTAMP) returning id", Long.class);
        var board = jdbcTemplate.queryForObject("insert into boards (board_group_id, code, name, popular_enabled, "
                + "popular_min_views, created_at, updated_at) values (?, 'pg_popular', 'pg', true, 10, LOCALTIMESTAMP, "
                + "LOCALTIMESTAMP) returning id", Long.class, group);
        boardPartitions.onBoardCreated(new BoardCreatedEvent(board));
        var article = jdbcTemplate.queryForObject("insert into articles (board_id, thread_no, title, content, created_at, "
                + "updated_at) values (?, 0, 't', 'c', LOCALTIMESTAMP, LOCALTIMESTAMP) returning id", Long.class, board);
        assertThatThrownBy(() -> jdbcTemplate.update("insert into boards (board_group_id, code, name, popular_min_views, "
                + "created_at, updated_at) values (?, 'pg_popular_bad', 'pg', -1, LOCALTIMESTAMP, LOCALTIMESTAMP)", group))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbcTemplate.update("insert into popular_articles (article_id, board_id, reason, created_at, "
                + "updated_at) values (?, ?, 'VIEW', LOCALTIMESTAMP, LOCALTIMESTAMP)", article, board + 1000))
                .isInstanceOf(DataIntegrityViolationException.class);
        jdbcTemplate.update("insert into popular_articles (article_id, board_id, reason, created_at, updated_at) "
                + "values (?, ?, 'VIEW', LOCALTIMESTAMP, LOCALTIMESTAMP)", article, board);
        assertThatThrownBy(() -> jdbcTemplate.update("delete from articles where id = ?", article))
                .isInstanceOf(DataIntegrityViolationException.class);

        jdbcTemplate.update("delete from popular_articles where article_id = ?", article);
        jdbcTemplate.update("delete from articles where id = ?", article);
        boardPartitions.onBoardDeleting(new BoardDeletingEvent(board));
        jdbcTemplate.update("delete from boards where id = ?", board);
        jdbcTemplate.update("delete from board_groups where id = ?", group);
    }

    /** The plan of the search query shape (TextMatch) for this pattern, sequential scans turned off. */
    private String explain(String pattern) {
        return jdbcTemplate.execute((org.springframework.jdbc.core.ConnectionCallback<String>) connection -> {
            try (var statement = connection.createStatement()) {
                statement.execute("SET enable_seqscan = off");
            }
            try (var explain = connection.prepareStatement("EXPLAIN select id from articles where lower(title) like ? escape '\\'")) {
                explain.setString(1, pattern);
                var lines = new StringBuilder();
                try (var rows = explain.executeQuery()) {
                    while (rows.next()) {
                        lines.append(rows.getString(1)).append('\n');
                    }
                }
                return lines.toString();
            } finally {
                try (var statement = connection.createStatement()) {
                    statement.execute("RESET enable_seqscan");
                }
            }
        });
    }

    @Test
    void v44GivesEveryPostPartitionTheSkinsSpareColumns() {
        var group = jdbcTemplate.queryForObject("insert into board_groups (code, name, created_at, updated_at) "
                + "values ('pg_extra', 'pg', LOCALTIMESTAMP, LOCALTIMESTAMP) returning id", Long.class);
        var board = jdbcTemplate.queryForObject("insert into boards (board_group_id, code, name, skin_options, created_at, "
                + "updated_at) values (?, 'pg_extra', 'pg', '{\"regions\":[]}', LOCALTIMESTAMP, LOCALTIMESTAMP) returning id",
                Long.class, group);
        boardPartitions.onBoardCreated(new BoardCreatedEvent(board));
        var article = jdbcTemplate.queryForObject("insert into articles (board_id, thread_no, title, content, extra_1, "
                + "extra_5, extra_num_1, extra_num_2, extra_date_1, created_at, updated_at) values (?, 0, 't', 'c', '판매중', "
                + "?, 9000000000, -1, DATE '2026-12-31', LOCALTIMESTAMP, LOCALTIMESTAMP) returning id", Long.class, board,
                "가".repeat(255));
        assertThat(jdbcTemplate.queryForMap("select extra_1, extra_num_1, extra_date_1 from articles where id = ?", article))
                .containsEntry("extra_1", "판매중").containsEntry("extra_num_1", 9_000_000_000L);
        assertThatThrownBy(() -> jdbcTemplate.update("update articles set extra_2 = ? where id = ?", "가".repeat(256), article))
                .isInstanceOf(DataIntegrityViolationException.class);

        jdbcTemplate.update("delete from articles where id = ?", article);
        boardPartitions.onBoardDeleting(new BoardDeletingEvent(board));
        jdbcTemplate.update("delete from boards where id = ?", board);
        jdbcTemplate.update("delete from board_groups where id = ?", group);
    }

    /** Every partition gets V132's column and index, and the list of the posts with a picture reads that index. */
    @Test
    void postsWithAPictureAreListedFromAnIndex() {
        var group = jdbcTemplate.queryForObject("insert into board_groups (code, name, created_at, updated_at) "
                + "values ('pg_photo', 'pg', LOCALTIMESTAMP, LOCALTIMESTAMP) returning id", Long.class);
        var board = jdbcTemplate.queryForObject("insert into boards (board_group_id, code, name, created_at, updated_at) "
                + "values (?, 'pg_photo', 'pg', LOCALTIMESTAMP, LOCALTIMESTAMP) returning id", Long.class, group);
        assertThat(jdbcTemplate.queryForObject("select photo_filter from boards where id = ?", Boolean.class, board)).isFalse();
        boardPartitions.onBoardCreated(new BoardCreatedEvent(board));
        jdbcTemplate.update("insert into articles (board_id, thread_no, title, content, created_at, updated_at, has_photo) "
                + "select ?, -n, 'pg', 'pg', LOCALTIMESTAMP, LOCALTIMESTAMP, n % 50 = 0 from generate_series(1, 5000) n", board);
        jdbcTemplate.execute("analyze articles");
        var plan = String.join("\n", jdbcTemplate.queryForList("explain select id from articles where board_id = " + board
                + " and has_photo order by thread_no, reply_path limit 20", String.class));
        assertThat(plan).contains("Index Scan", "has_photo").doesNotContain("Seq Scan", "Sort");
    }

    /** Notices stay in their place among the posts, so a list page is read in the index's order, a deep one from it alone. */
    @Test
    void v155ReadsAListWithItsNoticesInIndexOrder() {
        var group = jdbcTemplate.queryForObject("insert into board_groups (code, name, created_at, updated_at) "
                + "values ('pg_order', 'pg', LOCALTIMESTAMP, LOCALTIMESTAMP) returning id", Long.class);
        var board = jdbcTemplate.queryForObject("insert into boards (board_group_id, code, name, created_at, updated_at) "
                + "values (?, 'pg_order', 'pg', LOCALTIMESTAMP, LOCALTIMESTAMP) returning id", Long.class, group);
        boardPartitions.onBoardCreated(new BoardCreatedEvent(board));
        var category = jdbcTemplate.queryForObject("insert into board_categories (board_id, name) values (?, '서버') returning id",
                Long.class, board);
        jdbcTemplate.update("insert into articles (board_id, thread_no, title, content, created_at, updated_at, is_notice, category_id) "
                + "select ?, -n, 'pg', 'pg', LOCALTIMESTAMP, LOCALTIMESTAMP, n % 500 = 0, case when n % 2 = 0 then ?::bigint end "
                + "from generate_series(1, 5000) n", board, category);
        jdbcTemplate.execute("vacuum analyze articles");
        var from = " from articles where board_id = " + board;
        var order = " order by thread_no, reply_path limit 20";
        for (var query : new String[]{"select id, title" + from + order,
                "select id, title" + from + " and category_id = " + category + order}) {
            assertThat(String.join("\n", jdbcTemplate.queryForList("explain " + query, String.class))).as(query)
                    .contains("Index Scan").doesNotContain("Seq Scan", "Sort");
        }
        assertThat(String.join("\n", jdbcTemplate.queryForList("explain select id" + from + order + " offset 2000", String.class)))
                .contains("Index Only Scan").doesNotContain("Sort");
    }

    /** Every partition gets the column, its index and the foreign key: a deleted category leaves its posts without one. */
    @Test
    void v119FilesPostsOfEveryPartitionUnderACategoryThatMayGo() {
        var group = jdbcTemplate.queryForObject("insert into board_groups (code, name, created_at, updated_at) "
                + "values ('pg_category', 'pg', LOCALTIMESTAMP, LOCALTIMESTAMP) returning id", Long.class);
        var board = jdbcTemplate.queryForObject("insert into boards (board_group_id, code, name, created_at, updated_at) "
                + "values (?, 'pg_category', 'pg', LOCALTIMESTAMP, LOCALTIMESTAMP) returning id", Long.class, group);
        assertThat(jdbcTemplate.queryForObject("select category_mode from boards where id = ?", String.class, board)).isEqualTo("OFF");
        boardPartitions.onBoardCreated(new BoardCreatedEvent(board));
        var category = jdbcTemplate.queryForObject("insert into board_categories (board_id, name) values (?, '서버') returning id",
                Long.class, board);
        var article = jdbcTemplate.queryForObject("insert into articles (board_id, thread_no, title, content, category_id, "
                + "created_at, updated_at) values (?, 0, 't', 'c', ?, LOCALTIMESTAMP, LOCALTIMESTAMP) returning id",
                Long.class, board, category);
        assertThat(jdbcTemplate.queryForObject("select count(*) from pg_indexes where schemaname = ? and tablename = ? "
                + "and indexdef like '%(category_id, board_id, thread_no, reply_path)%'", Integer.class, SCHEMA,
                "articles_b" + board)).isEqualTo(1);
        assertThatThrownBy(() -> jdbcTemplate.update("update articles set category_id = ? where id = ?", category + 1000, article))
                .isInstanceOf(DataIntegrityViolationException.class);
        jdbcTemplate.update("delete from board_categories where id = ?", category);
        assertThat(jdbcTemplate.queryForMap("select category_id from articles where id = ?", article)).containsEntry("category_id", null);

        jdbcTemplate.update("insert into board_categories (board_id, name) values (?, '남은 것')", board);
        jdbcTemplate.update("delete from articles where id = ?", article);
        boardPartitions.onBoardDeleting(new BoardDeletingEvent(board));
        jdbcTemplate.update("delete from boards where id = ?", board);
        assertThat(jdbcTemplate.queryForObject("select count(*) from board_categories where board_id = ?", Integer.class, board)).isZero();
        jdbcTemplate.update("delete from board_groups where id = ?", group);
    }

    @Test
    void v26PartitionsPostsByBoardAndLogsByMonth() {
        assertThat(jdbcTemplate.queryForList("select c.relname || ':' || p.partstrat::text from pg_partitioned_table p "
                + "join pg_class c on c.oid = p.partrelid join pg_namespace n on n.oid = c.relnamespace "
                + "where n.nspname = ? and not c.relispartition", String.class, SCHEMA)).containsExactlyInAnyOrder(
                "articles:l", "article_comments:l", "article_votes:l", "article_attachments:l",
                "admin_audit_logs:r", "member_audit_logs:r", "board_audit_logs:r", "security_audit_logs:r",
                "visit_logs:r", "search_logs:r", "attachment_downloads:r", "point_histories:r",
                "error_logs:r", "not_found_logs:r", "attack_logs:r", "mcp_usage:r", "rate_limit_logs:r", "attendance_checks:r", "slow_query_logs:r",
                "mail_request_logs:r", "banner_daily_stats:r", "popup_daily_stats:r");
        assertThat(constraint("pk_banner_daily_stats")).isEqualTo("PRIMARY KEY (banner_id, stat_date, slot)");
        assertThat(constraint("pk_popup_daily_stats")).isEqualTo("PRIMARY KEY (popup_id, stat_date)");
        assertThat(constraint("mcp_usage_pkey")).isEqualTo("PRIMARY KEY (id, usage_month)");
        assertThat(constraint("articles_pkey")).isEqualTo("PRIMARY KEY (id, board_id)");
        assertThat(constraint("uk_article_attachments_stored")).isEqualTo("UNIQUE (stored_name, board_id)");
        assertThat(constraint("fk_article_comments_parent"))
                .isEqualTo("FOREIGN KEY (parent_id, board_id) REFERENCES article_comments(id, board_id)");
        assertThat(constraint("fk_polls_article")).isEqualTo("FOREIGN KEY (article_id, board_id) REFERENCES articles(id, board_id)");
        assertThat(constraint("uq_visit_logs_date_visitor")).isEqualTo("UNIQUE (visit_date, visitor_key)");
        var month = YearMonth.now(storageTimeZone.zone());
        for (var ahead : new int[]{0, MonthlyPartitions.MONTHS_AHEAD}) {
            assertThat(exists(MonthlyPartitions.partition(new PartitionedTable("security_audit_logs", "created_at", false),
                    month.plusMonths(ahead)))).as("month +" + ahead).isTrue();
        }
        monthlyPartitions.ensure();
        assertThat(jdbcTemplate.queryForObject("select count(*) from pg_inherits i join pg_class c on c.oid = i.inhparent "
                + "join pg_namespace n on n.oid = c.relnamespace where n.nspname = ? and c.relname = 'visit_logs'",
                Integer.class, SCHEMA)).as("run again").isGreaterThanOrEqualTo(MonthlyPartitions.MONTHS_AHEAD + 1);
    }

    @Test
    void v35SearchesPostsAndCommentsThroughTrigramIndexes() {
        assertThat(constraint("ck_search_logs_field")).as("V34").contains("'ALL'", "'COMMENT'", "'SITE'");
        // V56 puts pg_bigm indexes in place of the pg_trgm ones where pg_bigm is installed (and the test user may
        // create it); elsewhere the pg_trgm ones stay.
        var kind = jdbcTemplate.queryForObject("select count(*) from pg_extension where extname = 'pg_bigm'",
                Integer.class) > 0 ? "bigm" : "trgm";
        for (var index : new String[]{"idx_articles_title_", "idx_articles_content_", "idx_article_comments_content_"}) {
            assertThat(jdbcTemplate.queryForObject("select indexdef from pg_indexes where schemaname = ? and indexname = ?",
                    String.class, SCHEMA, index + kind)).as(index + kind).contains("USING gin", "lower(", "gin_" + kind + "_ops");
            assertThat(jdbcTemplate.queryForObject("select count(*) from pg_indexes where schemaname = ? and indexname = ?",
                    Integer.class, SCHEMA, index + (kind.equals("bigm") ? "trgm" : "bigm"))).as("only one kind").isZero();
        }
        var group = jdbcTemplate.queryForObject("insert into board_groups (code, name, created_at, updated_at) "
                + "values ('pg_trgm', 'pg', LOCALTIMESTAMP, LOCALTIMESTAMP) returning id", Long.class);
        var board = jdbcTemplate.queryForObject("insert into boards (board_group_id, code, name, created_at, updated_at) "
                + "values (?, 'pg_trgm', 'pg', LOCALTIMESTAMP, LOCALTIMESTAMP) returning id", Long.class, group);
        boardPartitions.onBoardCreated(new BoardCreatedEvent(board));
        jdbcTemplate.update("insert into articles (board_id, thread_no, title, content, created_at, updated_at) "
                + "values (?, 0, 'Searchable Postgres 게시판', 'c', LOCALTIMESTAMP, LOCALTIMESTAMP)", board);
        // The query shape Hibernate sends for a search word (TextMatch): a new board partition has the index too.
        var plan = explain("%postgres%");
        assertThat(plan).contains("Bitmap Index Scan").contains("articles_b" + board).contains("lower");
        if (kind.equals("bigm")) {
            assertThat(explain("%게시%")).as("two letters use the pg_bigm index").contains("Bitmap Index Scan");
        }
        assertThat(jdbcTemplate.queryForObject("select count(*) from articles where lower(title) like ? escape '\\'",
                Integer.class, "%게시판%")).isEqualTo(1);
        var trgm = jdbcTemplate.queryForObject("select quote_ident(n.nspname) from pg_extension e join pg_namespace n "
                + "on n.oid = e.extnamespace where e.extname = 'pg_trgm'", String.class);
        assertThat(jdbcTemplate.queryForObject("select array_length(" + trgm + ".show_trgm('게시판'), 1)", Integer.class))
                .as("Korean letters make trigrams only when the database's LC_CTYPE is a UTF-8 locale (INSTALL.md)")
                .isPositive();
        jdbcTemplate.update("delete from articles where board_id = ?", board);
        boardPartitions.onBoardDeleting(new BoardDeletingEvent(board));
        jdbcTemplate.update("delete from boards where id = ?", board);
        jdbcTemplate.update("delete from board_groups where id = ?", group);
    }

    @Test
    void aBoardGetsItsPartitionsWhenMadeAndLosesThemWhenDeleted() {
        var group = jdbcTemplate.queryForObject("insert into board_groups (code, name, created_at, updated_at) "
                + "values ('pg_part', 'pg', LOCALTIMESTAMP, LOCALTIMESTAMP) returning id", Long.class);
        var board = jdbcTemplate.queryForObject("insert into boards (board_group_id, code, name, created_at, updated_at) "
                + "values (?, 'pg_part', 'pg', LOCALTIMESTAMP, LOCALTIMESTAMP) returning id", Long.class, group);
        boardPartitions.onBoardCreated(new BoardCreatedEvent(board));
        var article = jdbcTemplate.queryForObject("insert into articles (board_id, thread_no, title, content, created_at, "
                + "updated_at) values (?, 0, 't', 'c', LOCALTIMESTAMP, LOCALTIMESTAMP) returning id", Long.class, board);
        jdbcTemplate.update("insert into article_comments (article_id, board_id, content, created_at, updated_at) "
                + "values (?, ?, 'c', LOCALTIMESTAMP, LOCALTIMESTAMP)", article, board);
        assertThat(jdbcTemplate.queryForObject("select tableoid::regclass::text from articles where id = ?", String.class, article))
                .isEqualTo("articles_b" + board);
        assertThat(jdbcTemplate.queryForObject("select tableoid::regclass::text from article_comments where article_id = ?",
                String.class, article)).isEqualTo("article_comments_b" + board);

        jdbcTemplate.update("delete from article_comments where article_id = ?", article);
        jdbcTemplate.update("delete from articles where id = ?", article);
        boardPartitions.onBoardDeleting(new BoardDeletingEvent(board));
        jdbcTemplate.update("delete from boards where id = ?", board);
        jdbcTemplate.update("delete from board_groups where id = ?", group);
        for (var table : new String[]{"articles", "article_comments", "article_votes", "article_attachments"}) {
            assertThat(exists(table + "_b" + board)).as(table).isFalse();
        }
    }

    private String constraint(String name) {
        return jdbcTemplate.queryForObject("select pg_get_constraintdef(c.oid) from pg_constraint c join pg_namespace n "
                + "on n.oid = c.connamespace join pg_class t on t.oid = c.conrelid where n.nspname = ? and c.conname = ? "
                + "and not t.relispartition and c.conparentid = 0", String.class, SCHEMA, name);
    }

    private boolean exists(String table) {
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject("select to_regclass(?) is not null", Boolean.class, table));
    }
}
