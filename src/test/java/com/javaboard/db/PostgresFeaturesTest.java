package com.javaboard.db;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.errorlog.NotFoundLog;
import com.javaboard.dto.board.ArticleSearch;
import com.javaboard.dto.common.SearchWords;
import com.javaboard.dto.dbtable.DbTableRow;
import com.javaboard.dto.dbtable.DbTableSort;
import com.javaboard.dto.dbtable.DbTableView;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.board.ArticleSearchRepository;
import com.javaboard.repository.board.FoundPost;
import com.javaboard.repository.board.ArticleSummaryRepository;
import com.javaboard.repository.board.PostSearch;
import com.javaboard.repository.common.UpdateOrInsert;
import com.javaboard.repository.errorlog.NotFoundLogRepository;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.dbtable.DbTableService;
import com.javaboard.service.partition.BoardPartitions;
import com.javaboard.service.partition.LogRetention;
import com.javaboard.service.partition.MonthlyPartitions;
import com.javaboard.service.partition.PartitionedTables;
import com.javaboard.service.request.RequestKeys;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.service.system.DatabaseServer;
import com.javaboard.service.wordfilter.WordFilterList;
import com.javaboard.support.InParallel;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.Session;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.support.TransactionTemplate;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The features whose SQL the H2 tests cannot show, on a real PostgreSQL with the real migrations: writing, listing
 * and searching posts through the web (the search indexes and the list queries as PostgreSQL plans them), a search that
 * would read too long stopped by the database, the monthly partitions made at startup and dropped with their rows, counter rows written from many requests at once
 * ({@code UpdateOrInsert}, {@code RequestKeys}: a lost insert aborts a PostgreSQL transaction), and a value two
 * requests add to their session at once ({@code LightSessionsAutoConfiguration}). Opt-in like
 * {@link PostgresFlywayMigrationTest} ({@code JAVABOARD_PG_TEST_URL}), in its own schema. Usernames start with
 * "pgf-".
 */
@EnabledIfEnvironmentVariable(named = "JAVABOARD_PG_TEST_URL", matches = ".+")
@TestPropertySource(properties = {
        "spring.flyway.enabled=true",
        "spring.flyway.create-schemas=true",
        "spring.jpa.hibernate.ddl-auto=validate",
        "javaboard.search.read-time=1s"
})
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PostgresFeaturesTest extends BoardWebTest {

    static final String SCHEMA = PostgresTestSchema.name();

    @Autowired
    private PartitionedTables tables;

    @Autowired
    private MonthlyPartitions monthly;

    @Autowired
    private LogRetention retention;

    @Autowired
    private DbTableService dbTables;

    @Autowired
    private DatabaseServer databaseServer;

    @Autowired
    private UpdateOrInsert updateOrInsert;

    @Autowired
    private RequestKeys requestKeys;

    @Autowired
    private NotFoundLogRepository notFoundLogs;

    @Autowired
    private FindByIndexNameSessionRepository<? extends Session> sessions;

    @Autowired
    private TransactionTemplate transactions;

    @Autowired
    private SiteSettingRepository settingRows;

    @Autowired
    private SettingCache settingCache;

    @Autowired
    private ArticleSearchRepository articleSearch;

    @Autowired
    private ArticleSummaryRepository summaries;

    @Autowired
    private BoardPartitions partitions;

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
        var group = openGroup("pgf_group", "피지 그룹");
        board = board(group, "pgf_board", "피지 게시판", true);
        board(group, "pgf_other", "피지 다른 게시판", true);
        partitions.checkExistingBoards();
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

        assertThat(page(browser(), "/search?q=" + q("포스트그레스"))).contains("class=\"search-total\">2<",
                "/boards/pgf_board/" + first + "\"", "/boards/pgf_board/" + second + "\"");
        assertThat(page(browser(), "/search?q=" + q("포스트그레스 파티션"))).contains("class=\"search-total\">1<",
                "/boards/pgf_board/" + first + "\"");
        assertThat(page(browser(), "/search?q=" + q("고양이"))).contains("/boards/pgf_board/" + second + "\"");
        assertThat(page(browser(), "/boards/pgf_board?field=TITLE&q=" + q("포스트그레스")))
                .contains("포스트그레스 파티션 이야기").doesNotContain("/boards/pgf_board/" + second + "\"");
        // With a word too short for the indexes.
        for (var words : List.of("포스트그레스 글", "고양이 다른", "글 포스트그레스 낱말")) {
            assertThat(page(browser(), "/search?q=" + q(words))).as(words).contains("class=\"search-total\">1<",
                    "/boards/pgf_board/" + second + "\"");
            assertThat(page(browser(), "/boards/pgf_board?q=" + q(words))).as(words).contains("/boards/pgf_board/" + second + "\"")
                    .doesNotContain("/boards/pgf_board/" + first + "\"");
        }
    }

    /** Every query of one board's posts reads its partition alone, however many boards there are. */
    @Test
    void aDeepPageOfABoardReadsNoOtherBoardsPartition() {
        assertThat(postPartitions(() -> summaries.findOnBoard(board.getId(), List.of(first, second))))
                .containsExactly("articles_b" + board.getId());
    }

    @Test
    void theResultsOfASearchAreReadFromTheirOwnBoardsAlone() {
        var found = List.of(new FoundPost(second, board.getId()), new FoundPost(first, board.getId()));
        assertThat(postPartitions(() -> assertThat(articleSearch.read(found)).extracting(read -> read.post().getId())
                .containsExactly(second, first))).containsExactly("articles_b" + board.getId());
    }

    /** The partitions of {@code articles} the statement was planned with: PostgreSQL locks each until the transaction ends. */
    private List<String> postPartitions(Runnable query) {
        return transactions.execute(status -> {
            query.run();
            return jdbcTemplate.queryForList("""
                    SELECT c.relname FROM pg_locks l JOIN pg_class c ON c.oid = l.relation
                    WHERE l.pid = pg_backend_pid() AND c.relkind = 'r' AND c.relname LIKE 'articles\\_%'
                    ORDER BY c.relname""", String.class);
        });
    }

    /** Every word is common and few posts have them all: read for the short one, but only as long as the site allows. */
    @Test
    void aSearchThatWouldReadForTooLongIsStoppedByTheDatabase() {
        var many = board(openGroup("pgf_many_group", "피지 많은 그룹"), "pgf_many", "피지 많은 글", true);
        jdbcTemplate.update("INSERT INTO articles (board_id, author_id, title, content, created_at, updated_at, thread_no) "
                + "SELECT ?, ?, '흔한낱말 ' || n, 'r7', now(), now(), -n FROM generate_series(1, 1200) n", many.getId(), Long.valueOf(userId("pgf-writer")));
        var asked = new AtomicInteger();
        // Slow from the second query on: the first only looks at the newest posts.
        Specification<Article> slow = (root, query, cb) -> asked.getAndIncrement() == 0 ? cb.disjunction()
                : cb.isNotNull(cb.function("pg_sleep", Object.class, cb.literal(0.1)));
        var search = new PostSearch(ArticleSearch.Field.ALL, SearchWords.of("흔한낱말 r7"), 3, null, false, List.of(many.getId()),
                slow, List.of());
        assertThatThrownBy(() -> articleSearch.narrowed(search)).isInstanceOf(QueryTimeoutException.class);
        assertThat(asked).hasValue(2);
    }

    /** Set directly: {@code siteSettings()} puts settings back after the class, when its schema is gone. */
    private void hideFromSearch(String words) {
        var key = WordFilterList.SEARCH_HIDDEN.settingKey();
        var setting = settingRows.findById(key).orElseThrow();
        setting.setSettingValue(words);
        settingRows.saveAndFlush(setting);
        settingCache.onSaved(new SiteSettingChangedEvent(key));
    }

    @Test
    void searchHiddenWordsLeavePostsOutWhereverTheSearchFoundThem() throws Exception {
        var writer = member("pgf-writer");
        long kept = write(writer, board, "살구나무 1000 할인", "보통 글");
        long inTitle = write(writer, board, "살구나무 100%_할인", "보통 글");
        long inContent = write(writer, board, "살구나무 상자", "본문에 [AD].Best \\d 있는 글");
        for (long id : new long[] {kept, inTitle, inContent}) {
            submitForm(writer, "/boards/pgf_board/" + id, "/boards/pgf_board/" + id + "/comments", Map.of("content", "자두파이 댓글"));
        }
        hideFromSearch("없는낱말\n100%_할인\n[ad].best \\d");
        try {
            for (var search : new String[] {"/search?q=" + q("살구나무"), "/search?q=" + q("자두파이"),
                    "/boards/pgf_board?field=ALL&q=" + q("자두파이"), "/boards/pgf_board?field=COMMENT&q=" + q("자두파이"),
                    "/boards/pgf_board?field=TITLE_CONTENT&q=" + q("살구나무"), "/boards/pgf_board?field=AUTHOR&q=" + q("피지쓴이")}) {
                assertThat(page(browser(), search)).as(search).contains("/boards/pgf_board/" + kept)
                        .doesNotContain("/boards/pgf_board/" + inTitle, "/boards/pgf_board/" + inContent);
            }
        } finally {
            hideFromSearch("");
        }
        assertThat(page(browser(), "/search?q=" + q("자두파이"))).contains("/boards/pgf_board/" + inTitle, "/boards/pgf_board/" + inContent);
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

    /** The 15th's cleanup drops an old month of the point history, and with it who signed in on which of its days. */
    @Test
    void anOldMonthOfPointsGoesWithItsSignInDays() {
        long writer = Long.parseLong(userId("pgf-writer"));
        jdbcTemplate.execute("CREATE TABLE point_histories_p202001 PARTITION OF point_histories FOR VALUES FROM ('2020-01-01') TO ('2020-02-01')");
        for (var row : Map.of("LOGIN", "2020-01-04", "ARTICLE_READ", "990001").entrySet()) {
            jdbcTemplate.update("INSERT INTO point_once (user_id, ref_type, ref_id, ref_action, created_at) VALUES (?, 'TEST', ?, ?, '2020-01-04 12:00:00')",
                    writer, row.getValue(), row.getKey());
        }
        assertThat(retention.removeExpired()).contains("point_histories_p202001");
        assertThat(jdbcTemplate.queryForList("SELECT ref_action FROM point_once WHERE user_id = ? AND ref_type = 'TEST'", String.class, writer))
                .containsExactly("ARTICLE_READ");
    }

    @Test
    void theDatabaseServerTellsItsVersionAndSinceWhenItRuns() {
        var running = databaseServer.running();
        assertThat(running.name()).isEqualTo("PostgreSQL");
        assertThat(running.version()).matches("[0-9.]+");
        assertThat(running.startedAt()).isBefore(Instant.now());
    }

    /** The DB table screen: one line for a table with its partitions, the entities' real fields and indexes, and no rows. */
    @Test
    void theDbTableScreenReadsTheRealCatalog() {
        jdbcTemplate.execute("ANALYZE users");
        var list = dbTables.tables("", DbTableSort.TOTAL, false);
        assertThat(list.available()).isTrue();
        assertThat(list.tableCount()).isEqualTo(list.tables().size()).isGreaterThan(90);
        assertThat(list.tables()).allSatisfy(table -> assertThat(table.description()).as(table.name()).isNotEmpty());
        assertThat(list.tables()).extracting(DbTableRow::name).contains("articles", "search_logs", "flyway_schema_history")
                .noneMatch(name -> name.matches(".*_(p\\d{6}|b\\d+|default)"));
        assertThat(dbTables.tables("search_logs", DbTableSort.TOTAL, false).tables().getFirst().partitions()).matches("월별 \\d+개");

        var articles = dbTables.table("articles");
        assertThat(articles.summary().partitions()).matches("게시판별 \\d+개");
        assertThat(articles.indexes()).anySatisfy(index -> assertThat(index.kind()).isEqualTo("기본 키"))
                .allSatisfy(index -> assertThat(index.size()).as(index.name()).isNotEqualTo("0B"));

        var users = dbTables.table("users");
        assertThat(users.summary().rowEstimate()).isEqualTo(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM users", Long.class));
        assertThat(users.fields().getFirst()).isEqualTo(new DbTableView.Field("id", "bigint", true, "자동 번호"));
        assertThat(users.indexes().getFirst().fields()).isEqualTo("id");
        assertThatThrownBy(() -> dbTables.table(MonthlyPartitions.partition(tables.byMonth().getFirst(), monthly.currentMonth())))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void countsFromRequestsInParallelEndInOneRow() throws Exception {
        int writers = 8;
        var ip = "203.0.113.77";
        // A day that has a partition: one of this month (the table is partitioned by month).
        var day = monthly.currentMonth().atDay(2);
        assertThat(InParallel.run(writers, n -> {
            var now = Instant.now();
            return updateOrInsert.apply(
                    () -> notFoundLogs.addHits(ip, day, 403, true, 1, "/pgf-missing", "pgf-agent", now),
                    () -> new NotFoundLog(ip, day, 403, true, 1, "/pgf-missing", "pgf-agent", now, now));
        })).containsOnly(true);

        assertThat(jdbcTemplate.queryForList(
                "SELECT hit_count FROM not_found_logs WHERE ip_address = ? AND seen_on = ?", Long.class, ip, day))
                .as("one row with every hit, although the writers raced for the insert")
                .containsExactly((long) writers);
    }

    /** A lost insert aborts a PostgreSQL transaction: the answer is read in a new one. */
    @Test
    void theSameAppRequestInParallelIsDoneOnce() throws Exception {
        var member = members().id("pgf-writer");
        var answers = InParallel.run(6, n -> requestKeys.once(member, "pgf-same-request-1", "test", Integer.class,
                () -> jdbcTemplate.update("INSERT INTO article_scraps (user_id, board_id, article_id, created_at) "
                        + "VALUES (?, ?, ?, CURRENT_TIMESTAMP)", member, board.getId(), first)));
        assertThat(answers).containsOnly(1);
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM article_scraps WHERE user_id = ?", Integer.class, member))
                .isEqualTo(1);
    }

    @Test
    void theLaterOfTwoSameNewSessionValuesIsKept() {
        keepsTheLaterValue(sessions);
    }

    /** Both requests read the session before either adds the value. */
    private static <S extends Session> void keepsTheLaterValue(FindByIndexNameSessionRepository<S> sessions) {
        var session = sessions.createSession();
        var id = session.getId();
        sessions.save(session);
        var first = sessions.findById(id);
        var later = sessions.findById(id);
        first.setAttribute("pgf-value", "first");
        later.setAttribute("pgf-value", "later");
        sessions.save(first);
        sessions.save(later);
        assertThat((String) sessions.findById(id).getAttribute("pgf-value")).isEqualTo("later");
        sessions.deleteById(id);
    }

    @Test
    void aSignInAndItsFirstPagesInParallelShowNoErrorPage() throws Exception {
        // A login link brings the page to come back to, so the browser has a session before it signs in.
        var client = browser();
        var form = filledIn(client, MEMBER_LOGIN + "?next=/boards/pgf_board", Map.of("username", "pgf-writer", "password", PASSWORD));
        assertThat(InParallel.run(2, n -> location(postForm(client, MEMBER_LOGIN, form)))).as("the button pressed twice")
                .isSubsetOf("/boards/pgf_board", "/");

        var signedIn = member("pgf-writer");
        assertThat(InParallel.run(2, n -> get(signedIn, "/").statusCode())).as("two pages at once").containsOnly(200);
    }
}
