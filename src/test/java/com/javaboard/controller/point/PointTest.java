package com.javaboard.controller.point;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.dto.message.MessageForm;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.service.message.MessageService;
import com.javaboard.service.partition.PartitionedTable;
import com.javaboard.service.point.PointExpiry;
import com.javaboard.service.point.PointRetention;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.net.http.HttpClient;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Points: a board's points set by administrators; writing, commenting and authors deleting (taken back, with the
 * deletion's score; a manager's deletion takes nothing); reading charged once and refused when members cannot pay
 * (visitors offered to sign in; authors, managers and administrators free); signing in once a day; messages (earning
 * never to oneself and a daily number, a charge on every message); administrators' grants (audited, notified); expiry and paying back a negative balance; all
 * off with the point system. Usernames start with "pt-"; settings are put back after each test.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PointTest extends BoardWebTest {

    private static final String ADMIN = "pt-admin";
    private static final String SUPER = "pt-super";
    private static final List<String> SETTINGS = List.of("point.enabled", "point.login", "point.message_send",
            "point.message_daily_limit", "point.expire_days", "point.comment_article_days");

    @Autowired
    private AdminUserRepository adminUserRepository;

    @Autowired
    private MessageService messages;

    @Autowired
    private PointExpiry expiry;

    @Autowired
    private PointRetention retention;

    private Board board;

    @BeforeAll
    void seed() {
        members(Map.ofEntries(Map.entry("pt-writer", "포인트작가"), Map.entry("pt-reader", "포인트독자"),
                Map.entry("pt-manager", "포인트지기"), Map.entry("pt-mod", "포인트글쓴이"), Map.entry("pt-login", "포인트로그인"),
                Map.entry("pt-sender", "포인트발신"), Map.entry("pt-receiver", "포인트수신"), Map.entry("pt-gift", "포인트선물"),
                Map.entry("pt-off", "포인트꺼짐"), Map.entry("pt-retire", "포인트보관"), Map.entry("pt-race", "포인트동시")));
        grantAllAdminMenus(adminUserRepository.save(new AdminUser(
                userRepository.save(new User(ADMIN, passwordEncoder.encode(PASSWORD))), AdminRole.ADMIN)));
        adminUserRepository.save(new AdminUser(userRepository.save(new User(SUPER, passwordEncoder.encode(PASSWORD))), AdminRole.SUPER_ADMIN));
        board = board(openGroup("pt_group", "포인트 그룹"), "pt_board", "포인트 게시판", true);
        grantDefaults("BOARD", board.getId());
        allow("BOARD", board.getId(), AclPermission.MANAGE, AclSubjectType.USER, userId("pt-manager"));
        setting("point.enabled", "true");
    }

    @AfterEach
    void restoreSettings() {
        setting("point.enabled", "true");
        setting("point.login", "10");
        setting("point.message_send", "1");
        setting("point.message_daily_limit", "10");
        setting("point.expire_days", "0");
        setting("point.comment_article_days", "90");
    }

    @AfterAll
    void switchOff() {
        setting("point.enabled", "false");
    }

    private void setting(String key, String value) {
        assertThat(SETTINGS).contains(key);
        jdbcTemplate.update("UPDATE site_settings SET setting_value = ? WHERE setting_key = ?", value, key);
    }

    private long points(String username) {
        return jdbcTemplate.queryForObject("SELECT points FROM users WHERE username = ?", Long.class, username);
    }

    private String rules(boolean enabled, int write, int read, int comment, int articleDelete, int commentDelete) {
        return """
                {"enabled":%s,"write":%d,"read":%d,"comment":%d,"articleDelete":%d,"commentDelete":%d,"recommended":0}
                """.formatted(enabled, write, read, comment, articleDelete, commentDelete);
    }

    private void boardRules(String body) throws Exception {
        assertThat(sendJson("PUT", "/api/admin/boards/" + board.getId() + "/points", ADMIN, PASSWORD, body).statusCode())
                .isEqualTo(200);
    }

    private String post(long id) {
        return "/boards/" + board.getCode() + "/" + id;
    }

    private long comment(HttpClient client, long article, String content) throws Exception {
        var location = location(submitForm(client, post(article), post(article) + "/comments", Map.of("content", content)));
        return Long.parseLong(location.substring(location.lastIndexOf('-') + 1));
    }

    private int grant(String username, long points, String reason) throws Exception {
        return sendJson("POST", "/api/admin/points/grants", ADMIN, PASSWORD, """
                {"username":"%s","points":%d,"reason":"%s"}
                """.formatted(username, points, reason)).statusCode();
    }

    @Test
    void aRecommendGivesTheAuthorPointsOncePerMemberAndTakingItBackReturnsThem() throws Exception {
        jdbcTemplate.update("UPDATE boards SET use_recommend = TRUE, use_disrecommend = TRUE WHERE id = ?", board.getId());
        try {
            boardRules("""
                    {"enabled":true,"write":0,"read":0,"comment":0,"articleDelete":0,"commentDelete":0,"recommended":7}
                    """);
            assertThat(sendJson("GET", "/api/admin/boards/" + board.getId() + "/points", ADMIN, PASSWORD, "").body())
                    .contains("\"recommended\":7");
            long article = write(member("pt-mod"), board, "추천 포인트 글", "본문");
            long before = points("pt-mod");
            var reader = member("pt-reader");
            var vote = Map.of("type", "UP");
            submitForm(reader, post(article), post(article) + "/vote", vote);
            assertThat(points("pt-mod")).isEqualTo(before + 7);
            submitForm(reader, post(article), post(article) + "/vote", Map.of("type", "DOWN"));
            assertThat(points("pt-mod")).isEqualTo(before);
            submitForm(reader, post(article), post(article) + "/vote", vote);
            assertThat(points("pt-mod")).as("once per member and post").isEqualTo(before);
            submitForm(member("pt-manager"), post(article), post(article) + "/vote", vote);
            assertThat(points("pt-mod")).isEqualTo(before + 7);

            assertThat(sendJson("PUT", "/api/admin/boards/" + board.getId() + "/points", ADMIN, PASSWORD, """
                    {"enabled":true,"write":0,"read":0,"comment":0,"articleDelete":0,"commentDelete":0,"recommended":-1}
                    """).statusCode()).isEqualTo(400);
        } finally {
            jdbcTemplate.update("UPDATE boards SET use_recommend = FALSE, use_disrecommend = FALSE WHERE id = ?", board.getId());
            boardRules(rules(false, 0, 0, 0, 0, 0));
        }
    }

    @Test
    void administratorsSetEachBoardsPoints() throws Exception {
        var path = "/api/admin/boards/" + board.getId() + "/points";
        boardRules(rules(true, 10, -5, 2, -3, -1));
        var read = sendJson("GET", path, ADMIN, PASSWORD, "");
        assertThat(JsonPath.parse(read.body()).read("$.read", Integer.class)).isEqualTo(-5);
        assertThat(lastAudit("BOARD_POINT_UPDATE")).containsEntry("target_id", String.valueOf(board.getId()));
        assertThat(sendJson("PUT", path, ADMIN, PASSWORD, rules(true, 200_000, 0, 0, 0, 0)).statusCode()).isEqualTo(400);
        assertThat(sendJson("GET", "/api/admin/boards/999999/points", ADMIN, PASSWORD, "").statusCode()).isEqualTo(404);

        var client = browser();
        login(client, ADMIN, PASSWORD);
        assertThat(get(client, "/admin/boards").body()).contains("class=\"edit-points ", "id=\"points-dialog\"",
                "boards-ui/board-points-");
    }

    @Test
    void writingAndCommentingGivePointsAndAuthorsDeletingTakesThemBack() throws Exception {
        boardRules(rules(true, 10, 0, 2, -3, -1));
        var writer = member("pt-writer");
        long before = points("pt-writer");
        long article = write(writer, board, "포인트 글", "본문");
        assertThat(points("pt-writer")).isEqualTo(before + 10);
        long first = comment(writer, article, "첫 댓글");
        assertThat(points("pt-writer")).isEqualTo(before + 12);

        // The author deletes the comment: its 2 points go back and the deletion costs 1.
        submitForm(writer, post(article), post(article) + "/comments/" + first + "/delete", Map.of());
        assertThat(points("pt-writer")).isEqualTo(before + 9);
        comment(writer, article, "둘째 댓글");
        assertThat(points("pt-writer")).isEqualTo(before + 11);

        // The post goes with the author's comment: 10 and 2 back, and 3 for deleting; the balance may go negative.
        submitForm(writer, post(article), post(article) + "/delete", Map.of());
        assertThat(points("pt-writer")).isEqualTo(before - 4);
        assertThat(jdbcTemplate.queryForList("SELECT entry_type FROM point_histories h JOIN users u ON u.id = h.user_id "
                + "WHERE u.username = 'pt-writer' ORDER BY h.id", String.class))
                .containsSubsequence("EARN", "EARN", "CANCEL", "USE", "EARN", "CANCEL", "CANCEL", "USE"); // a list, not text
    }

    @Test
    void commentsOnPostsOlderThanTheSettingEarnNothingButStillPayACharge() throws Exception {
        boardRules(rules(true, 0, 0, 2, 0, 0));
        var writer = member("pt-writer");
        long article = write(writer, board, "오래된 글", "본문");
        jdbcTemplate.update("UPDATE articles SET created_at = ? WHERE id = ?",
                java.sql.Timestamp.from(java.time.Instant.now().minus(java.time.Duration.ofDays(91))), article);
        long before = points("pt-writer");
        comment(writer, article, "늦은 댓글");
        assertThat(points("pt-writer")).as("older than 90 days").isEqualTo(before);

        setting("point.comment_article_days", "100");
        comment(writer, article, "기준 안 댓글");
        assertThat(points("pt-writer")).as("within 100 days").isEqualTo(before + 2);

        setting("point.comment_article_days", "0");
        comment(writer, article, "제한 없음 댓글");
        assertThat(points("pt-writer")).as("no limit").isEqualTo(before + 4);

        setting("point.comment_article_days", "90");
        boardRules(rules(true, 0, 0, -1, 0, 0));
        comment(writer, article, "사용료 댓글");
        assertThat(points("pt-writer")).as("a charge still applies").isEqualTo(before + 3);
    }

    @Test
    void aManagerDeletingSomeoneElsesPostTakesNothing() throws Exception {
        boardRules(rules(true, 10, 0, 0, -3, -1));
        var author = member("pt-mod");
        long before = points("pt-mod");
        long article = write(author, board, "지울 글", "본문");
        var manager = member("pt-manager");
        long managerBefore = points("pt-manager");
        submitForm(manager, post(article), post(article) + "/delete", Map.of());
        assertThat(points("pt-mod")).isEqualTo(before + 10);
        assertThat(points("pt-manager")).isEqualTo(managerBefore);
    }

    @Test
    void readingIsChargedOnceAndRefusedWhenMembersCannotPay() throws Exception {
        boardRules(rules(true, 0, -5, 0, 0, 0));
        var writer = member("pt-writer");
        long article = write(writer, board, "유료 글", "본문");
        long writerPoints = points("pt-writer");

        var reader = member("pt-reader");
        jdbcTemplate.update("UPDATE users SET points = 0 WHERE username = 'pt-reader'");
        var refused = get(reader, post(article));
        assertThat(refused.statusCode()).isEqualTo(403);
        assertThat(refused.body()).contains("포인트가 부족합니다.");

        assertThat(grant("pt-reader", 7, "읽기용")).isEqualTo(201);
        assertThat(get(reader, post(article)).statusCode()).isEqualTo(200);
        assertThat(points("pt-reader")).isEqualTo(2);
        assertThat(get(reader, post(article)).statusCode()).as("read again: free").isEqualTo(200);
        assertThat(points("pt-reader")).isEqualTo(2);

        assertThat(get(writer, post(article)).statusCode()).isEqualTo(200);
        assertThat(points("pt-writer")).as("the author reads free").isEqualTo(writerPoints);
        var manager = member("pt-manager");
        var managerPoints = points("pt-manager");
        assertThat(get(manager, post(article)).statusCode()).isEqualTo(200);
        assertThat(points("pt-manager")).isEqualTo(managerPoints);
        var admin = browser();
        login(admin, ADMIN, PASSWORD);
        assertThat(get(admin, post(article)).statusCode()).isEqualTo(200);

        var visitor = get(browser(), post(article));
        assertThat(visitor.statusCode()).isEqualTo(403);
        assertThat(visitor.body()).contains("로그인한 회원만 이 글을 볼 수 있습니다.");
    }

    @Test
    void signingInGivesPointsOnceADayToMembersAndAdministrators() throws Exception {
        long before = points("pt-login");
        member("pt-login");
        member("pt-login");
        assertThat(points("pt-login")).isEqualTo(before + 10);
        login(browser(), ADMIN, PASSWORD);
        login(browser(), ADMIN, PASSWORD);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM point_histories h JOIN users u ON u.id = h.user_id "
                + "WHERE u.username = ? AND h.ref_action = 'LOGIN'", Integer.class, ADMIN))
                .as("administrator accounts earn it once a day too").isEqualTo(1);
    }

    @Test
    void messagesEarnUpToADailyNumberNeverToOneselfAndAlwaysPayACharge() {
        setting("point.message_daily_limit", "2");
        Long sender = Long.valueOf(userId("pt-sender"));
        long before = points("pt-sender");
        messages.send(sender, form("포인트수신"));
        assertThat(points("pt-sender")).isEqualTo(before + 1);
        messages.send(sender, form("포인트발신"));
        assertThat(points("pt-sender")).as("to oneself").isEqualTo(before + 1);
        messages.send(sender, form("포인트수신"));
        messages.send(sender, form("포인트수신"));
        assertThat(points("pt-sender")).as("two a day").isEqualTo(before + 2);

        // A negative score is a usage charge: every message pays it, to oneself too, and none is sent without it.
        setting("point.message_send", "-1");
        messages.send(sender, form("포인트발신"));
        assertThat(points("pt-sender")).isEqualTo(before + 1);
        jdbcTemplate.update("UPDATE users SET points = 0 WHERE username = 'pt-sender'");
        long sent = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM messages WHERE sender_id = ?", Long.class, sender);
        assertThatThrownBy(() -> messages.send(sender, form("포인트발신"))).hasMessageContaining("포인트가 부족합니다.");
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM messages WHERE sender_id = ?", Long.class, sender))
                .isEqualTo(sent);
    }

    private static MessageForm form(String nickname) {
        var form = new MessageForm(List.of(nickname), "포인트 쪽지");
        form.setContent("내용");
        return form;
    }

    @Test
    void administratorsGiveAndTakePointsWithAReasonTheMemberSees() throws Exception {
        long before = points("pt-gift");
        assertThat(grant("pt-gift", 100, "가입 축하")).isEqualTo(201);
        assertThat(points("pt-gift")).isEqualTo(before + 100);
        var audit = lastAudit("POINT_GRANT");
        assertThat(audit).containsEntry("target_id", userId("pt-gift"));
        assertThat(audit.get("detail").toString()).contains("points=100").doesNotContain("축하");
        assertThat(jdbcTemplate.queryForObject("SELECT summary FROM notifications n JOIN users u ON u.id = n.user_id "
                + "WHERE u.username = 'pt-gift' AND n.notification_type = 'POINT' ORDER BY n.id DESC LIMIT 1", String.class))
                .isEqualTo("+100점 · 가입 축하");
        assertThat(grant("pt-gift", -30, "정정")).isEqualTo(201);
        assertThat(points("pt-gift")).isEqualTo(before + 70);

        assertThat(grant("pt-gift", 0, "영")).isEqualTo(400);
        assertThat(grant("pt-nobody", 10, "없음")).isEqualTo(404);
        // The super administrator is no member; other administrators are (members too) and get points.
        assertThat(grant(SUPER, 10, "최고 관리자")).isEqualTo(404);

        var admin = browser();
        login(admin, ADMIN, PASSWORD);
        assertThat(get(admin, "/admin/points?member=pt-gift").body()).contains("가입 축하", "정정", "class=\"point-balance ",
                "points-ui/points-", "id=\"grant-dialog\"");
        assertThat(get(admin, "/admin/points?member=pt-nobody").body()).contains("회원을 찾을 수 없습니다.");
        var gift = member("pt-gift");
        assertThat(get(gift, "/my/points").body()).contains("가입 축하", "class=\"my-point-balance ");
        assertThat(get(gift, "/notifications").body()).contains("관리자", "가 포인트를 조정했습니다.");
        assertThat(get(gift, "/").body()).contains(" point-link ", "href=\"/my/points\"");
    }

    @Test
    void earnedPointsExpireAndPayBackANegativeBalanceFirst() throws Exception {
        setting("point.expire_days", "1");
        jdbcTemplate.update("UPDATE users SET points = -4 WHERE username = 'pt-gift'");
        assertThat(grant("pt-gift", 10, "만료 시험")).isEqualTo(201);
        assertThat(points("pt-gift")).isEqualTo(6);
        assertThat(jdbcTemplate.queryForObject("SELECT remaining_points FROM point_histories WHERE description = '만료 시험'",
                Long.class)).as("4 paid the debt").isEqualTo(6);

        assertThat(expiry.expireDue(Instant.now())).isZero();
        assertThat(expiry.expireDue(Instant.now().plus(Duration.ofDays(2)))).isGreaterThanOrEqualTo(6);
        assertThat(points("pt-gift")).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM point_histories WHERE entry_type = 'EXPIRE' "
                + "AND user_id = ?", Integer.class, Long.valueOf(userId("pt-gift")))).isPositive();
        assertThat(expiry.expireDue(Instant.now().plus(Duration.ofDays(2)))).as("nothing due twice").isZero();
    }

    @Test
    void pointsLeftInAMonthPastItsRetentionGoBeforeTheMonthIsDropped() throws Exception {
        assertThat(grant("pt-retire", 30, "보관 시험")).isEqualTo(201);
        assertThat(points("pt-retire")).isPositive();
        long userId = Long.parseLong(userId("pt-retire"));
        // A stand-in for the month's partition (H2 has none): this member's rows only, so other tests' points stay.
        jdbcTemplate.execute("CREATE TABLE \"pt_retire_part\" AS SELECT * FROM point_histories WHERE user_id = " + userId);
        try {
            retention.beforeDrop(new PartitionedTable("point_histories", "created_at", false), "pt_retire_part");
        } finally {
            jdbcTemplate.execute("DROP TABLE \"pt_retire_part\"");
        }
        assertThat(points("pt-retire")).isZero();
        assertThat(jdbcTemplate.queryForList("SELECT description FROM point_histories WHERE user_id = ? "
                + "AND entry_type = 'EXPIRE'", String.class, userId)).contains("보관 기간이 지나 소멸");
        retention.beforeDrop(new PartitionedTable("audit_logs", "created_at", false), "no_such_table");
    }

    @Test
    void nothingIsEarnedOrChargedWhileThePointSystemIsOff() throws Exception {
        boardRules(rules(true, 10, -5, 0, 0, 0));
        setting("point.enabled", "false");
        var off = member("pt-off");
        long before = points("pt-off");
        long article = write(off, board, "꺼진 글", "본문");
        assertThat(points("pt-off")).isEqualTo(before);
        assertThat(get(browser(), post(article)).statusCode()).isEqualTo(200);
        assertThat(get(off, "/").body()).doesNotContain(" point-link ");
    }

    /**
     * Grants and charges for one member at the same moment (two browsers, the app): the member's row is locked for
     * each change, so the balance is the sum of the history, never below zero for a charge that must be paid.
     */
    @Test
    void grantsAndChargesAtOnceKeepTheBalanceAndHistoryTogether(@Autowired com.javaboard.service.point.PointLedger ledger)
            throws Exception {
        long user = Long.parseLong(userId("pt-race"));
        var start = new java.util.concurrent.CountDownLatch(1);
        var pool = java.util.concurrent.Executors.newFixedThreadPool(8);
        var refused = new java.util.concurrent.atomic.AtomicInteger();
        try {
            var done = new java.util.ArrayList<java.util.concurrent.Future<?>>();
            for (int i = 0; i < 20; i++) {
                var ref = String.valueOf(i);
                done.add(pool.submit(() -> {
                    start.await();
                    transactionTemplate.executeWithoutResult(status -> ledger.apply(com.javaboard.service.point.PointChange
                            .once(user, 10, com.javaboard.domain.point.PointReason.ADMIN_GRANT, "race-" + ref, null)));
                    return null;
                }));
                done.add(pool.submit(() -> {
                    start.await();
                    try {
                        transactionTemplate.executeWithoutResult(status -> ledger.apply(com.javaboard.service.point.PointChange
                                .once(user, -15, com.javaboard.domain.point.PointReason.ARTICLE_READ, "race-" + ref, null)
                                .payable()));
                    } catch (com.javaboard.exception.BusinessException notEnough) {
                        refused.incrementAndGet();
                    }
                    return null;
                }));
            }
            start.countDown();
            for (var task : done) {
                task.get(60, java.util.concurrent.TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }
        long balance = jdbcTemplate.queryForObject("SELECT points FROM users WHERE id = ?", Long.class, user);
        long history = jdbcTemplate.queryForObject("SELECT COALESCE(SUM(delta_points), 0) FROM point_histories WHERE user_id = ?",
                Long.class, user);
        assertThat(balance).isEqualTo(history).isEqualTo(200 - 15L * (20 - refused.get())).isNotNegative();
        assertThat(jdbcTemplate.queryForObject("SELECT MIN(balance_after) FROM point_histories WHERE user_id = ?",
                Long.class, user)).isNotNegative();
    }
}
