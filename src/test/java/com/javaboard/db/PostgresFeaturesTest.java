package com.javaboard.db;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.errorlog.NotFoundLog;
import com.javaboard.repository.common.UpdateOrInsert;
import com.javaboard.repository.errorlog.NotFoundLogRepository;
import com.javaboard.service.partition.MonthlyPartitions;
import com.javaboard.service.partition.PartitionedTables;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.support.TransactionTemplate;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The features whose SQL the H2 tests cannot show, on a real PostgreSQL with the real migrations: writing, listing
 * and searching posts through the web (the search indexes and the list queries as PostgreSQL plans them), the
 * monthly partitions made at startup and dropped with their rows, and counter rows written from many requests at
 * once ({@code UpdateOrInsert}: a lost insert aborts a PostgreSQL transaction). Opt-in like
 * {@link PostgresFlywayMigrationTest} ({@code JAVABOARD_PG_TEST_URL}), in its own schema. Usernames start with
 * "pgf-".
 */
@EnabledIfEnvironmentVariable(named = "JAVABOARD_PG_TEST_URL", matches = ".+")
@TestPropertySource(properties = {
        "spring.flyway.enabled=true",
        "spring.flyway.create-schemas=true",
        "spring.jpa.hibernate.ddl-auto=validate"
})
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PostgresFeaturesTest extends BoardWebTest {

    static final String SCHEMA = PostgresTestSchema.name();

    @Autowired
    private PartitionedTables tables;

    @Autowired
    private MonthlyPartitions monthly;

    @Autowired
    private UpdateOrInsert updateOrInsert;

    @Autowired
    private NotFoundLogRepository notFoundLogs;

    @Autowired
    private TransactionTemplate transactions;

    private Board board;
    private long first;
    private long second;

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        PostgresTestSchema.register(registry, SCHEMA);
    }

    @BeforeAll
    void seed() throws Exception {
        members(Map.of("pgf-writer", "피지쓴이"));
        board = board(openGroup("pgf_group", "피지 그룹"), "pgf_board", "피지 게시판", true);
        var writer = member("pgf-writer");
        first = write(writer, board, "포스트그레스 파티션 이야기", "달마다 나뉜 기록");
        second = write(writer, board, "다른 글", "본문에만 포스트그레스 낱말");
        var path = "/boards/pgf_board/" + second;
        submitForm(writer, path, path + "/comments", Map.of("content", "고양이 댓글"));
    }

    @AfterAll
    void dropSchema() {
        PostgresTestSchema.drop(jdbcTemplate, SCHEMA);
    }

    private static String q(String words) {
        return URLEncoder.encode(words, StandardCharsets.UTF_8);
    }

    @Test
    void postsAreWrittenListedReadAndSearched() throws Exception {
        assertThat(page(browser(), "/boards/pgf_board")).contains("포스트그레스 파티션 이야기", "다른 글");
        assertThat(page(browser(), "/boards/pgf_board/" + second)).contains("본문에만 포스트그레스 낱말", "고양이 댓글");
        assertThat(page(browser(), "/")).contains("포스트그레스 파티션 이야기");

        assertThat(page(browser(), "/search?q=" + q("포스트그레스"))).contains(">2건<",
                "/boards/pgf_board/" + first + "\"", "/boards/pgf_board/" + second + "\"");
        assertThat(page(browser(), "/search?q=" + q("포스트그레스 파티션"))).contains(">1건<",
                "/boards/pgf_board/" + first + "\"");
        assertThat(page(browser(), "/search?q=" + q("고양이"))).contains("/boards/pgf_board/" + second + "\"");
        assertThat(page(browser(), "/boards/pgf_board?field=TITLE&q=" + q("포스트그레스")))
                .contains("포스트그레스 파티션 이야기").doesNotContain("/boards/pgf_board/" + second + "\"");
    }

    @Test
    void everyMonthlyTableHasThisMonthAndTheMonthsAheadAndAnOldMonthGoesWithItsRows() {
        var byMonth = tables.byMonth();
        assertThat(byMonth).isNotEmpty();
        var now = monthly.currentMonth();
        for (var table : byMonth) {
            assertThat(tables.partitions(table)).extracting(PartitionedTables.Partition::name)
                    .as(table.name())
                    .contains(MonthlyPartitions.partition(table, now),
                            MonthlyPartitions.partition(table, now.plusMonths(MonthlyPartitions.MONTHS_AHEAD)));
        }

        var table = byMonth.getFirst();
        var old = YearMonth.of(2020, 1);
        var partition = MonthlyPartitions.partition(table, old);
        jdbcTemplate.execute("CREATE TABLE " + partition + " PARTITION OF " + table.name()
                + " FOR VALUES FROM ('2020-01-01') TO ('2020-02-01')");
        assertThat(tables.exists(partition)).isTrue();

        transactions.executeWithoutResult(status -> monthly.drop(table, old));

        assertThat(tables.exists(partition)).isFalse();
        assertThat(tables.partitions(table)).extracting(PartitionedTables.Partition::name).doesNotContain(partition);
    }

    @Test
    void countsFromManyRequestsAtOnceEndInOneRow() throws Exception {
        int writers = 8;
        var ip = "203.0.113.77";
        // A month that has a partition: this one (the table is partitioned by month).
        var month = monthly.currentMonth().atDay(1);
        var start = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(writers);
        try {
            var results = new ArrayList<Future<Boolean>>();
            for (int i = 0; i < writers; i++) {
                results.add(pool.submit(() -> {
                    start.await();
                    var now = Instant.now();
                    return updateOrInsert.apply(
                            () -> notFoundLogs.addHits(ip, month, 1, "/pgf-missing", "pgf-agent", now),
                            () -> new NotFoundLog(ip, month, 1, "/pgf-missing", "pgf-agent", now, now));
                }));
            }
            start.countDown();
            for (var result : results) {
                assertThat(result.get(30, TimeUnit.SECONDS)).isTrue();
            }
        } finally {
            pool.shutdownNow();
        }

        assertThat(jdbcTemplate.queryForList(
                "SELECT hit_count FROM not_found_logs WHERE ip_address = ? AND month_start = ?", Long.class, ip, month))
                .as("one row with every hit, although the writers raced for the insert")
                .containsExactly((long) writers);
    }
}
