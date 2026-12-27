package com.javaboard.controller.attendance;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.service.attendance.AttendanceGames;
import com.javaboard.service.attendance.AttendanceRpsSettings;
import com.javaboard.service.attendance.AttendanceSettings;
import com.javaboard.service.board.home.SiteMenu;
import com.javaboard.service.member.MemberPurgeService;
import com.javaboard.service.settings.AdminListSettings;
import com.javaboard.support.InParallel;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.net.http.HttpClient;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import static com.javaboard.support.TextOrder.inOrder;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Attendance: once a day with a greeting, random points times the multiplier on a matched length (a 1-character
 * limit makes the drawn length always 1), arrival and streak bonuses, the week's ranking, members deleting their own
 * greeting (points taken back, the day stays used) and administrators deleting one (points stay), and the day going on
 * after a member is purged. Usernames start with "attend-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AttendanceTest extends BoardWebTest {

    private static final String ADMIN = "attend-admin";

    @Autowired
    private AdminUserRepository adminUserRepository;
    @Autowired
    private MemberPurgeService purges;

    @BeforeAll
    void seed() {
        members(Map.of("attend-first", "출석일등", "attend-second", "출석이등", "attend-third", "출석삼등", "attend-streak", "출석연속",
                "attend-broken", "출석끊김", "attend-delete", "출석삭제", "attend-other", "출석다른", "attend-admin-deleted", "출석관리삭제"));
        members(Map.of("attend-race", "출석동시", "attend-purged", "출석파기", "attend-after", "출석파기뒤", "attend-later",
                "출석더뒤"));
        grantAllAdminMenus(adminUserRepository.save(new AdminUser(userRepository.save(
                new User(ADMIN, passwordEncoder.encode(PASSWORD))), AdminRole.ADMIN)));
        set("point.enabled", "true");
        set("point.login", "0");
        set(AttendanceGames.MODE_KEY, "greeting");
        set(AttendanceSettings.MIN_POINTS_KEY, "3");
        set(AttendanceSettings.MAX_POINTS_KEY, "3");
        set(AttendanceRpsSettings.MIN_LENGTH_KEY, "1");
        set(AttendanceRpsSettings.MAX_LENGTH_KEY, "1");
        set(AttendanceSettings.MULTIPLIER_KEY, "5");
        set(AttendanceSettings.ARRIVAL_BONUSES_KEY, "100,50");
        set(AttendanceSettings.STREAK_DAYS_KEY, "2");
        set(AttendanceSettings.STREAK_BONUS_KEY, "7");
    }

    @AfterAll
    void startingGame() {
        set(AttendanceRpsSettings.MIN_LENGTH_KEY, "5");
        set(AttendanceRpsSettings.MAX_LENGTH_KEY, "20");
        set(AttendanceGames.MODE_KEY, "rps");
    }

    @AfterEach
    void on() {
        set(AttendanceSettings.ENABLED_KEY, "true");
    }

    private void set(String key, String value) {
        siteSettings().set(key, value);
    }

    private static LocalDate today() {
        return LocalDate.now(ZoneId.of("Asia/Seoul"));
    }

    private long points(String username) {
        return jdbcTemplate.queryForObject("SELECT points FROM users WHERE username = ?", Long.class, username);
    }

    private long checkId(String username) {
        return jdbcTemplate.queryForObject("SELECT c.id FROM attendance_checks c JOIN users u ON u.id = c.user_id "
                + "WHERE u.username = ? AND c.check_date = ?", Long.class, username, today());
    }

    private String attend(HttpClient client, String greeting) throws Exception {
        var answer = submitForm(client, "/attendance", "/attendance", Map.of("greeting", greeting));
        return answer.statusCode() == 302 ? location(answer) : answer.body();
    }

    private void yesterday(String username, boolean deleted) {
        attended(username, today().minusDays(1), "어제", 900 + (int) (Long.parseLong(userId(username)) % 50), deleted);
    }

    /** An attendance of a day before, which the screens cannot make. */
    private void attended(String username, LocalDate day, String greeting, int rank, boolean deleted) {
        jdbcTemplate.update("INSERT INTO attendance_checks (user_id, check_date, greeting, typed_length, drawn_length, "
                        + "game, random_points, multiplier, arrival_rank, arrival_bonus, streak_days, streak_bonus, points, "
                        + "created_at, deleted_at) VALUES (?, ?, ?, 2, 1, 'greeting', 0, 1, ?, 0, 1, 0, 0, CURRENT_TIMESTAMP, ?)",
                Long.valueOf(userId(username)), day, greeting, rank,
                deleted ? java.sql.Timestamp.valueOf("2026-01-01 00:00:00") : null);
    }

    @Test
    void membersAttendOnceADayWithBonuses() throws Exception {
        // Other test classes share this database (a browser test checks in too): this test needs today's first arrival.
        jdbcTemplate.update("DELETE FROM attendance_checks WHERE check_date = ?", today());
        var first = member("attend-first");
        assertThat(page(first, "/attendance")).contains("attendance-form", "출석체크 방법",
                "출석하면 3점 중 무작위로", "덕담 글자수가 뽑힌 수와 같으면 기본 점수가 5배", "1등 100점, 2등 50점",
                "2일 연속으로 출석할 때마다 7점");
        assertThat(attend(first, "복")).isEqualTo("/attendance?attended");
        assertThat(points("attend-first")).as("3 × 5 + first arrival 100").isEqualTo(115);
        assertThat(attend(first, "복")).contains("오늘은 이미 출석했습니다.");
        assertThat(page(first, "/attendance")).as("the rules stay, below the day's list")
                .satisfies(inOrder("attendance-calendar", "id=\"attendance-greetings\"", "attendance-rules-card"));
        assertThat(page(first, "/attendance")).contains("attendance-result", "입력 1 / 예상 1 맞춤!", "1등 +100점")
                .doesNotContain("attendance-form").containsPattern("calendar-day[^\"]*attended[^\"]*today[^\"]*selected[^\"]*ring-2");

        assertThat(attend(member("attend-second"), "운")).isEqualTo("/attendance?attended");
        assertThat(points("attend-second")).isEqualTo(65);
        assertThat(attend(member("attend-third"), "  행  ")).isEqualTo("/attendance?attended");
        assertThat(points("attend-third")).as("past the arrival bonuses").isEqualTo(15);
        assertThat(attend(member("attend-other"), "길어요")).contains("덕담은 1~1자로 입력하세요.");
        assertThat(attend(member("attend-other"), " ")).contains("덕담을 입력하세요.");

        yesterday("attend-streak", false);
        assertThat(attend(member("attend-streak"), "연")).isEqualTo("/attendance?attended");
        assertThat(jdbcTemplate.queryForObject("SELECT streak_days FROM attendance_checks WHERE id = ?", Integer.class,
                checkId("attend-streak"))).isEqualTo(2);
        assertThat(points("attend-streak")).as("15 + every 2nd day 7").isEqualTo(22);
        yesterday("attend-broken", true);
        assertThat(attend(member("attend-broken"), "끊")).isEqualTo("/attendance?attended");
        assertThat(points("attend-broken")).as("a deleted day breaks the streak").isEqualTo(15);

        var visitor = page(browser(), "/attendance");
        assertThat(visitor).contains("attendance-login", "명예의 전당", "출석일등", "운").doesNotContain("attendance-form", "greeting-delete");
        assertThat(visitor).satisfies(inOrder("data-rank=\"1\"", "출석일등", "115점", "data-rank=\"2\"", "출석이등", "65점"));
        assertThat(location(postForm(browser(), "/attendance", Map.of("greeting", "복")))).as("visitors cannot attend")
                .isEqualTo("/login?expired");
        assertThat(page(browser(), "/")).contains("id=\"attendance-link\"");
        // Whatever the administrator's menu bar lists.
        set(SiteMenu.KEY, "처음 화면 | /");
        try {
            assertThat(page(browser(), "/")).contains(">처음 화면<", "id=\"attendance-link\"");
        } finally {
            set(SiteMenu.KEY, "");
        }

        set("point.enabled", "false");
        try {
            var other = member("attend-other");
            assertThat(page(other, "/attendance")).as("members cannot attend while points are off")
                    .contains("attendance-points-off", "관리자에게 포인트 설정을 요청하세요", "명예의 전당")
                    .doesNotContain("attendance-form", "출석체크 방법");
            assertThat(page(browser(), "/attendance")).contains("attendance-points-off").doesNotContain("attendance-login");
            assertThat(attend(other, "복")).contains("포인트 설정이 되지 않아서 출석을 할 수 없습니다.");
            assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM attendance_checks c JOIN users u ON u.id = c.user_id "
                    + "WHERE u.username = 'attend-other'", Integer.class)).isZero();
        } finally {
            set("point.enabled", "true");
        }
    }

    @Test
    void aDeletedGreetingGivesBackItsPointsAndTheDayStaysUsed() throws Exception {
        var member = member("attend-delete");
        assertThat(attend(member, "삭")).isEqualTo("/attendance?attended");
        long id = checkId("attend-delete");
        long earned = points("attend-delete");
        assertThat(earned).isPositive();
        var other = member("attend-other");
        assertThat(postForm(other, "/attendance/" + id + "/delete", Map.of("_csrf", "x")).statusCode()).isEqualTo(403);
        assertThat(submitForm(other, "/attendance", "/attendance/" + id + "/delete", Map.of()).statusCode())
                .as("someone else's greeting").isEqualTo(404);

        assertThat(location(submitForm(member, "/attendance", "/attendance/" + id + "/delete", Map.of())))
                .isEqualTo("/attendance?deleted");
        assertThat(points("attend-delete")).isZero();
        assertThat(lastAudit("ATTENDANCE_DELETE")).isNotNull();
        var page = page(member, "/attendance");
        assertThat(page).contains("오늘 덕담은 지웠습니다.").doesNotContain("attendance-form", "삭</p>")
                .doesNotContainPattern("calendar-day[^\"]*attended");
        assertThat(attend(member, "다")).contains("오늘은 이미 출석했습니다.");
    }

    @Test
    void administratorAccountsAttendAndSeeTheirPointsLikeMembers() throws Exception {
        var admin = browser();
        login(admin, ADMIN, PASSWORD);
        try {
            assertThat(page(admin, "/attendance")).contains("name=\"greeting\"");
            long before = points(ADMIN);
            assertThat(attend(admin, "덕")).isEqualTo("/attendance?attended");
            assertThat(points(ADMIN)).isGreaterThan(before);
            assertThat(page(admin, "/")).contains("point-balance");
            assertThat(page(admin, "/my/points")).contains("출석");
            for (var path : List.of("/my", "/my/profile")) {
                assertThat(get(admin, path).statusCode()).as("%s stays members only", path).isEqualTo(403);
            }
        } finally {
            // Keep the day's arrival ranks for the other tests.
            jdbcTemplate.update("DELETE FROM attendance_checks WHERE user_id = (SELECT id FROM users WHERE username = ?)", ADMIN);
        }
    }

    @Test
    void administratorsSetItUpAndDeleteGreetingsWithoutTakingPoints() throws Exception {
        var admin = browser();
        login(admin, ADMIN, PASSWORD);
        assertThat(page(admin, "/admin/attendance")).contains("attendance-settings", "선착순 보너스");
        var bad = sendJson("PUT", "/api/admin/attendance/settings", ADMIN, PASSWORD, """
                {"enabled":true,"minPoints":9,"maxPoints":3,"minLength":1,"maxLength":1,"multiplier":5,"arrivalBonuses":"100,50",
                 "streakDays":2,"streakBonus":7,"pageSize":20}""");
        assertProblem(bad, 400, "/api/admin/attendance/settings", AttendanceSettings.INVALID_RANGE);
        var badLengths = sendJson("PUT", "/api/admin/attendance/settings", ADMIN, PASSWORD, """
                {"enabled":true,"minPoints":3,"maxPoints":3,"minLength":21,"maxLength":20,"multiplier":5,
                 "arrivalBonuses":"100,50","streakDays":2,"streakBonus":7,"pageSize":20}""");
        assertProblem(badLengths, 400, "/api/admin/attendance/settings", AttendanceSettings.INVALID_LENGTH_RANGE);
        var badBonuses = sendJson("PUT", "/api/admin/attendance/settings", ADMIN, PASSWORD, """
                {"enabled":true,"minPoints":3,"maxPoints":3,"minLength":1,"maxLength":1,"multiplier":5,"arrivalBonuses":"100,x",
                 "streakDays":2,"streakBonus":7,"pageSize":20}""");
        assertThat(badBonuses.statusCode()).isEqualTo(400);
        var saved = sendJson("PUT", "/api/admin/attendance/settings", ADMIN, PASSWORD, """
                {"enabled":true,"minPoints":3,"maxPoints":3,"minLength":1,"maxLength":1,"multiplier":5,"arrivalBonuses":" 100, 50 ",
                 "streakDays":2,"streakBonus":7,"pageSize":15}""");
        assertThat(saved.statusCode()).isEqualTo(200);
        assertThat(saved.body()).contains("\"arrivalBonuses\":\"100,50\"", "\"pageSize\":15");

        assertThat(attend(member("attend-admin-deleted"), "관")).isEqualTo("/attendance?attended");
        long id = checkId("attend-admin-deleted");
        long earned = points("attend-admin-deleted");
        assertThat(sendJson("DELETE", "/api/admin/attendance/" + id, ADMIN, PASSWORD, "").statusCode()).isEqualTo(204);
        assertThat(points("attend-admin-deleted")).isEqualTo(earned);
        assertThat(lastAudit("ATTENDANCE_ADMIN_DELETE")).containsEntry("target_id", String.valueOf(id));
        assertThat(page(admin, "/admin/attendance")).contains("(삭제됨)");

        set(AttendanceSettings.ENABLED_KEY, "false");
        assertThat(get(browser(), "/attendance").statusCode()).isEqualTo(404);
        assertThat(page(browser(), "/")).doesNotContain("id=\"attendance-link\"");
    }

    @Test
    void administratorsReadADayAPageAtATime() throws Exception {
        var day = today().minusDays(40);
        var names = Map.of(1, "attend-first", 2, "attend-second", 3, "attend-third");
        names.forEach((rank, username) -> attended(username, day, "덕담", rank, false));
        set(AdminListSettings.PAGE_SIZE_KEY, "2");
        try {
            var admin = browser();
            login(admin, ADMIN, PASSWORD);
            assertThat(page(admin, "/admin/attendance?date=" + day)).contains("출석 3명", "출***", "at**********", "at***********",
                    "href=\"/admin/attendance?date=" + day + "&amp;page=2\"").doesNotContain("attend-first", "attend-second", "출석일등")
                    .satisfies(inOrder("/api/admin/attendance/" + checkId("attend-first", day) + "/personal",
                            "/api/admin/attendance/" + checkId("attend-second", day) + "/personal"));
            assertThat(page(admin, "/admin/attendance?date=" + day + "&page=2")).contains("/" + checkId("attend-third", day) + "/personal")
                    .doesNotContain("/" + checkId("attend-first", day) + "/personal");
            assertThat(page(admin, "/admin/attendance?date=" + day + "&page=9")).as("past the end: the last page")
                    .contains("/" + checkId("attend-third", day) + "/personal");
            assertThat(page(admin, "/admin/attendance?date=" + day.minusDays(1))).contains("출석 0명", "출석이 없습니다.")
                    .doesNotContain("class=\"pagination");
        } finally {
            set(AdminListSettings.PAGE_SIZE_KEY, String.valueOf(AdminListSettings.DEFAULT_PAGE_SIZE));
            jdbcTemplate.update("DELETE FROM attendance_checks WHERE check_date = ?", day);
        }
    }

    @Test
    void aMemberPurgedTheSameDayStopsNobodyElse() throws Exception {
        assertThat(attend(member("attend-purged"), "가")).isEqualTo("/attendance?attended");
        assertThat(attend(member("attend-after"), "나")).isEqualTo("/attendance?attended");
        var withdrawn = Instant.now().minusSeconds(60);
        var id = Long.valueOf(userId("attend-purged"));
        jdbcTemplate.update("UPDATE users SET status = 'WITHDRAWN', withdrawn_at = ? WHERE id = ?", Timestamp.from(withdrawn), id);
        assertThat(purges.purgeWithdrawnBefore(id, Instant.now())).isTrue();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM attendance_checks WHERE user_id = ?", Long.class, id)).isZero();

        assertThat(attend(member("attend-later"), "다")).isEqualTo("/attendance?attended");
        assertThat(rank("attend-later")).as("after the last one, not in the empty slot").isEqualTo(rank("attend-after") + 1);
    }

    private int rank(String username) {
        return jdbcTemplate.queryForObject("SELECT arrival_rank FROM attendance_checks WHERE id = ?", Integer.class,
                checkId(username));
    }

    /** Two browsers of one member pressing at the same moment: one attendance, one grant (the unique day key). */
    @Test
    void browsersAttendingInParallelAttendOnceAndEarnOnce() throws Exception {
        var browsers = java.util.List.of(member("attend-race"), member("attend-race"), member("attend-race"),
                member("attend-race"));
        InParallel.run(browsers.size(), n -> attend(browsers.get(n), "안"));
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM attendance_checks c JOIN users u ON u.id = c.user_id "
                + "WHERE u.username = 'attend-race' AND c.check_date = ?", Long.class, today())).isOne();
        long earned = jdbcTemplate.queryForObject("SELECT points FROM attendance_checks WHERE id = ?", Long.class,
                checkId("attend-race"));
        assertThat(points("attend-race")).isEqualTo(earned);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM point_once o JOIN users u ON u.id = o.user_id "
                + "WHERE u.username = 'attend-race'", Long.class)).isOne();
    }

    private Long checkId(String username, LocalDate day) {
        return jdbcTemplate.queryForObject("SELECT id FROM attendance_checks WHERE check_date = ? AND user_id = "
                + "(SELECT id FROM users WHERE username = ?)", Long.class, day, username);
    }
}
