package com.javaboard.manual;

import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.support.BrowserTestSupport;
import com.javaboard.support.FakeAnalyticsServer;
import com.javaboard.support.WithMailServices;
import com.jayway.jsonpath.JsonPath;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.FrameLocator;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Font;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.http.HttpClient;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Takes the screenshots of the administrator manual ({@code manual/}, published on GitHub Pages) from the real admin
 * screens with sample data, into {@code manual/assets/images}. Not a test of behaviour: run it after changing an admin
 * screen with {@code scripts/manual-screenshots.sh} (needs {@code ./gradlew playwrightInstall} and a Korean font such
 * as Noto Sans KR, otherwise Korean text shows as boxes).
 */
@Tag("browser")
@EnabledIfEnvironmentVariable(named = "JAVABOARD_MANUAL_SCREENSHOTS", matches = "true")
@WithMailServices
class AdminManualScreenshots extends BrowserTestSupport {

    private static final Path IMAGES = Path.of("manual/assets/images");
    private static final String ADMIN = "manual-admin";
    private static final String PASSWORD = "Manu4l!shot";

    private static final FakeAnalyticsServer GOOGLE = new FakeAnalyticsServer();

    @DynamicPropertySource
    static void google(DynamicPropertyRegistry registry) {
        GOOGLE.register(registry);
    }

    @AfterAll
    static void stopGoogle() {
        GOOGLE.stop();
    }

    /** Every admin menu page: file name, then address. */
    private static final List<String[]> MENUS = List.of(
            new String[]{"dashboard", "/admin/dashboard"},
            new String[]{"members", "/admin/members"},
            new String[]{"current-visitors", "/admin/current-visitors"},
            new String[]{"member-groups", "/admin/member-groups"},
            new String[]{"member-levels", "/admin/member-levels"},
            new String[]{"withdrawn-members", "/admin/withdrawn-members"},
            new String[]{"acl", "/admin/acl"},
            new String[]{"points", "/admin/points"},
            new String[]{"attendance", "/admin/attendance"},
            new String[]{"marketing", "/admin/marketing"},
            new String[]{"marketing-stats", "/admin/marketing-stats"},
            new String[]{"board-groups", "/admin/board-groups"},
            new String[]{"boards", "/admin/boards"},
            new String[]{"editor", "/admin/editor"},
            new String[]{"reports", "/admin/reports"},
            new String[]{"popular-articles", "/admin/popular-articles"},
            new String[]{"attachment-downloads", "/admin/attachment-downloads"},
            new String[]{"upload-usage", "/admin/upload-usage"},
            new String[]{"mcp", "/admin/mcp"},
            new String[]{"settings", "/admin/settings"},
            new String[]{"settings-file", "/admin/settings-file"},
            new String[]{"word-filter", "/admin/word-filter"},
            new String[]{"policies", "/admin/policies"},
            new String[]{"mail", "/admin/mail"},
            new String[]{"ai", "/admin/ai"},
            new String[]{"link-summary", "/admin/link-summary"},
            new String[]{"ad-check", "/admin/ad-check"},
            new String[]{"ai-answers", "/admin/ai-answers"},
            new String[]{"ai-usage", "/admin/ai-usage"},
            new String[]{"restrictions", "/admin/restrictions"},
            new String[]{"site-logos", "/admin/site-logos"},
            new String[]{"site-decorations", "/admin/site-decorations"},
            new String[]{"popups", "/admin/popups"},
            new String[]{"popup-new", "/admin/popups/new"},
            new String[]{"popup-stats", "/admin/popup-stats"},
            new String[]{"banner-slots", "/admin/banner-slots"},
            new String[]{"banner-groups", "/admin/banner-groups"},
            new String[]{"banners", "/admin/banners"},
            new String[]{"banner-stats", "/admin/banner-stats"},
            new String[]{"block-alerts", "/admin/block-alerts"},
            new String[]{"ip-blocks", "/admin/ip-blocks"},
            new String[]{"email-domain-blocks", "/admin/email-domain-blocks"},
            new String[]{"rate-limits", "/admin/rate-limits"},
            new String[]{"ip-activity", "/admin/ip-activity/rate-limits/1"},
            new String[]{"bot-block", "/admin/bot-block"},
            new String[]{"visit-stats", "/admin/visit-stats"},
            new String[]{"google-analytics", "/admin/google-analytics"},
            new String[]{"app-traffic", "/admin/app-traffic"},
            new String[]{"search-stats", "/admin/search-stats"},
            new String[]{"agent-stats", "/admin/agent-stats"},
            new String[]{"agent-search", "/admin/agent-search"},
            new String[]{"agent-addresses", "/admin/agent-search/900001"},
            new String[]{"audit-logs", "/admin/audit-logs"},
            new String[]{"member-audit-logs", "/admin/member-audit-logs"},
            new String[]{"board-audit-logs", "/admin/board-audit-logs"},
            new String[]{"security-logs", "/admin/security-logs"},
            new String[]{"attack-logs", "/admin/attack-logs"},
            new String[]{"error-logs", "/admin/error-logs"},
            new String[]{"error-logs-not-found", "/admin/error-logs?view=not-found"},
            new String[]{"mail-request-stats", "/admin/mail-request-stats"},
            new String[]{"mail-requests", "/admin/mail-requests"},
            new String[]{"slow-queries", "/admin/slow-queries"},
            new String[]{"users", "/admin/users"},
            new String[]{"menus", "/admin/menus"},
            new String[]{"partitions", "/admin/partitions"},
            // db-tables.png is not here: H2 has no catalog to show.
            new String[]{"system-status", "/admin/system-status"},
            new String[]{"system-alerts", "/admin/system-alerts"},
            new String[]{"emergency-alerts", "/admin/emergency-alerts#tab-settings"},
            new String[]{"otp", "/admin/otp"});

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AdminUserRepository adminUserRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private com.javaboard.config.StorageTimeZone storageTimeZone;

    /** A banner that has been on the site for ten days. */
    private long eventBanner;

    @BeforeAll
    void seedSampleData() throws Exception {
        var admin = adminUserRepository.save(new AdminUser(
                userRepository.save(new User(ADMIN, passwordEncoder.encode(PASSWORD))), AdminRole.SUPER_ADMIN));
        api("PUT", "/api/admin/users/" + admin.getId(), """
                {"nickname":"사이트지기","email":"manual-admin@example.com"}""");

        api("POST", "/api/admin/member-groups", """
                {"code":"VIP","name":"우수 회원","description":"활동이 많은 회원"}""");
        api("POST", "/api/admin/member-groups", """
                {"code":"STAFF","name":"운영진","description":"게시판 관리를 돕는 회원"}""");
        String[][] members = {{"hong01", "홍길동"}, {"minji", "김민지"}, {"seojun", "이서준"}, {"jiwoo", "박지우"}, {"haneul", "최하늘"}};
        for (var member : members) {
            api("POST", "/api/admin/members", """
                    {"username":"%s","password":"%s","email":"%s@example.com","nickname":"%s"}"""
                    .formatted(member[0], PASSWORD, member[0], member[1]));
        }

        long group = id(api("POST", "/api/admin/board-groups", """
                {"code":"community","name":"커뮤니티","sortOrder":1}"""));
        String[][] boards = {{"notice", "공지사항"}, {"free", "자유게시판"}, {"gallery", "갤러리"}, {"qna", "질문과 답변"}};
        for (int i = 0; i < boards.length; i++) {
            api("POST", "/api/admin/boards", """
                    {"groupId":%d,"code":"%s","name":"%s","description":" ","pageRows":20,
                     "deletedCommentDisplay":"SHOW_TEXT","sortOrder":%d,"useReport":%s}""".formatted(group, boards[i][0], boards[i][1], i, i > 0));
        }
        // 이서준 looks after the group's boards, 김민지 as well after 자유게시판, which has permissions of its own.
        givenTo("BOARD_GROUP", group, "seojun");
        givenTo("BOARD", jdbc.queryForObject("SELECT id FROM boards WHERE code = 'free'", Long.class), "seojun", "minji");
        jdbc.update("UPDATE boards SET skin = 'gallery' WHERE code = 'gallery'");
        jdbc.update("UPDATE boards SET skin = 'qna' WHERE code = 'qna'");

        String[][] posts = {
                {"hong01", "free", "가입 인사드립니다", "반갑습니다. 잘 부탁드려요."},
                {"minji", "free", "주말 모임 장소 추천해 주세요", "서울 근처면 좋겠습니다."},
                {"seojun", "free", "사이트 이용 후기", "글쓰기가 편하네요."},
                {"jiwoo", "qna", "비밀번호는 어디서 바꾸나요?", "마이페이지에서 찾지 못했어요."}};
        for (var post : posts) {
            var writer = memberClient(post[0]);
            var written = submitForm(writer, "/boards/" + post[1] + "/write", "/boards/" + post[1] + "/write",
                    Map.of("title", post[2], "content", post[3]));
            var path = location(written);
            submitForm(writer, path, path + "/comments", Map.of("content", "좋은 글 감사합니다."));
            get(writer, "/boards/" + post[1] + "?field=ALL&q=" + java.net.URLEncoder.encode("모임", java.nio.charset.StandardCharsets.UTF_8));
        }

        // A post reported by three members, for two reasons (the dashboard's 할 일, 신고 관리).
        var reported = "/boards/free/" + jdbc.queryForObject("SELECT id FROM articles WHERE title = '사이트 이용 후기'", Long.class);
        for (var reporter : List.of("minji", "jiwoo", "haneul")) {
            submitForm(memberClient(reporter), reported, reported + "/report",
                    Map.of("reason", reporter.equals("jiwoo") ? "도배" : "스팸·광고"));
        }

        // A blocked member, so the member list shows the reason and the last day.
        api("PATCH", "/api/admin/members/" + userRepository.findByUsername("haneul").orElseThrow().getId() + "/status", """
                {"status":"BLOCKED","reason":"광고 글 반복","expiresOn":"%s"}"""
                .formatted(java.time.LocalDate.now(storageTimeZone.zone()).plusDays(7)));

        // A member made an administrator who signs in without OTP (관리자 관리: 지정, OTP 제외).
        api("POST", "/api/admin/users/appoint", """
                {"nickname":"이서준","otpExempt":true}""");
        api("POST", "/api/admin/points/grants", """
                {"nickname":"홍길동","points":500,"reason":"이벤트 당첨"}""");
        api("POST", "/api/admin/ip-blocks", """
                {"address":"203.0.113.0/24","reason":"광고 글 반복","expiresOn":null}""");
        api("POST", "/api/admin/email-domain-blocks", """
                {"domains":"mailinator.com\\ntempmail.example","reason":"일회용 메일","expiresOn":null}""");
        for (var logo : List.of(List.of("가을", "", "", "AUTUMN"), List.of("설날", "2099-01-21T00:00", "2099-01-25T00:00", "NEW YEAR"))) {
            var picture = uploadFile("/api/admin/site-logos/images", ADMIN, PASSWORD, "logo.png", "image/png",
                    picture(logo.get(3), Color.WHITE, new Color(194, 65, 12), 300, 24));
            api("POST", "/api/admin/site-logos", """
                    {"name":"%s","imageFile":"%s","startsAt":"%s","endsAt":"%s"}""".formatted(logo.get(0),
                    JsonPath.parse(picture.body()).read("$.imageFile", String.class), logo.get(1), logo.get(2)));
        }
        var hung = new java.util.ArrayList<String>();
        for (var place : List.of(List.of("TOP", 1920, 120, 24), List.of("TOP_PHONE", 780, 96, 10), List.of("SIDE", 200, 520, 2))) {
            var picture = uploadFile("/api/admin/site-decorations/images/" + place.get(0), ADMIN, PASSWORD, "holiday.png", "image/png",
                    lanterns((int) place.get(1), (int) place.get(2), (int) place.get(3)));
            hung.add(JsonPath.parse(picture.body()).read("$.imageFile", String.class));
        }
        for (var days : List.of(List.of("추석", "2099-09-28T00:00", "2099-10-02T00:00"), List.of("설날", "2099-01-21T00:00", "2099-01-25T00:00"))) {
            api("POST", "/api/admin/site-decorations", """
                    {"name":"%s","topImage":"%s","topPhoneImage":"%s","leftImage":"%s","rightImage":"%4$s","startsAt":"%s","endsAt":"%s"}"""
                    .formatted(days.get(0), hung.get(0), hung.get(1), hung.get(2), days.get(1), days.get(2)));
        }
        api("POST", "/api/admin/popups", """
                {"name":"서비스 점검 안내","type":"LAYER","placement":"HOME","audience":"ALL","width":400,"height":300,
                 "contentFormat":"TEXT","content":"12월 20일 새벽 2시부터 4시까지 점검합니다.","hideDays":1}""");
        long meeting = id(api("POST", "/api/admin/popups", """
                {"name":"가을 정기 모임","type":"LAYER","placement":"ALL","audience":"MEMBER","width":400,"height":300,
                 "contentFormat":"TEXT","content":"정기 모임 신청을 받습니다.","hideDays":7}"""));
        api("PUT", "/api/admin/popups/" + meeting + "/on", "{\"on\":false}");
        long bannerGroup = id(api("POST", "/api/admin/banner-groups", """
                {"code":"home_top","name":"메인 광고","description":"첫 화면과 게시판 위","slots":["HOME_TOP","BOARD_TOP:PC","BOARD_TOP:PHONE"]}"""));
        long sidebarGroup = id(api("POST", "/api/admin/banner-groups", """
                {"code":"sidebar","name":"사이드바 광고","description":"오른쪽 메뉴 아래","slots":["SIDEBAR_BOTTOM"]}"""));
        // Error records: a server error and addresses that asked for pages that do not exist (crawlers).
        var now = java.time.LocalDateTime.now(storageTimeZone.zone());
        var alerted = LocalDate.now(storageTimeZone.zone()).minusDays(1);
        for (var alert : List.of(
                List.of("RATE_LIMIT", "없는 주소를 훑던 IP를 5분 동안 막았습니다", "IP 1개. 저절로 풀리니 지금 할 일은 없습니다."),
                List.of("SEND_DROPPED", "보내기 포기: MAIL", "메일을 5번 보내지 못해 버렸습니다."))) {
            jdbc.update("INSERT INTO admin_alerts (kind, alert_key, title, message, occurrences, first_at, last_at, confirmed_at) "
                    + "VALUES (?, 'manual', ?, ?, 1, ?, ?, ?)", alert.get(0), alert.get(1), alert.get(2),
                    alerted.atTime(13, 35), alerted.atTime(13, 35), alerted.atTime(14, 2));
        }
        jdbc.update("""
                INSERT INTO error_logs (status, method, path, exception_type, message, stack_trace, ip_address,
                                        user_agent, created_at)
                VALUES (500, 'POST', '/boards/free/write', 'java.lang.IllegalStateException', '첨부 폴더에 쓸 수 없습니다',
                        'java.lang.IllegalStateException: 첨부 폴더에 쓸 수 없습니다\n\tat com.javaboard.service.attachment.AttachmentStore.save(AttachmentStore.java:88)',
                        '198.51.100.23', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64)', ?)""", now.minusMinutes(42));
        Object[][] probes = {{"203.0.113.77", 1832, "/wp-login.php", "Mozilla/5.0 (compatible; scanner)"},
                {"198.51.100.5", 214, "/.env", "python-requests/2.32"}, {"192.0.2.44", 3, "/boards/fre", "Mozilla/5.0"}};
        for (var probe : probes) {
            jdbc.update("INSERT INTO not_found_logs (ip_address, seen_on, status, admin_area, hit_count, last_path, user_agent, "
                    + "first_seen_at, last_seen_at) VALUES (?, ?, 404, FALSE, ?, ?, ?, ?, ?)", probe[0], now.toLocalDate(),
                    probe[1], probe[2], probe[3], now.minusDays(2), now.minusMinutes(5));
        }

        Object[][] attacks = {{"203.0.113.77", "SQL", 41, "/search?q=1' UNION SELECT username,password FROM users--", "sqlmap/1.8.4#stable (https://sqlmap.org)", 5},
                {"203.0.113.77", "SCRIPT", 22, "/boards/free?q=<script>alert(1)</script>", "sqlmap/1.8.4#stable (https://sqlmap.org)", 5},
                {"198.51.100.5", "PROBE", 37, "/.env", "Mozilla/5.0 (compatible; zgrab/0.x)", 90},
                {"192.0.2.44", "FILE", 9, "/boards/free?page=../../../../etc/passwd", "python-requests/2.32.3", 200}};
        for (var attack : attacks) {
            jdbc.update("INSERT INTO attack_logs (ip_address, seen_on, kind, hit_count, last_request, user_agent, first_seen_at, last_seen_at) "
                    + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)", attack[0], now.toLocalDate(), attack[1], attack[2], attack[3], attack[4],
                    now.minusMinutes((int) attack[5] + 7), now.minusMinutes((int) attack[5]));
        }

        // Throttling records: a program that comes back, a search robot, an office and a lock of sign-ins.
        Object[][] throttled = {{"WEB", "203.0.113.77", 5, "PROGRAM", "python-requests", 48120, 2},
                {"SIGN_IN", "198.51.100.23", 15, "BROWSER", "Chrome, Windows", 12, 6},
                {"WEB", "192.0.2.44", 5, "BROWSERS", "", 36, 95}, {"WEB", "66.249.66.12", 5, "ROBOT", "구글봇", 80, 210},
                {"WEB", "203.0.113.77", 5, "PROGRAM", "python-requests", 39004, 300}, {"WEB_NOT_FOUND", "203.0.113.77", 5, "PROGRAM", "curl", 38, 640}};
        for (var one : throttled) {
            var at = now.minusMinutes((Integer) one[6]);
            jdbc.update("INSERT INTO rate_limit_logs (area, ip_address, blocked_until, agent_kind, agent_name, refused_count, created_at) "
                    + "VALUES (?, ?, ?, ?, ?, ?, ?)", one[0], one[1], at.plusMinutes((Integer) one[2]), one[3], one[4], one[5], at);
        }
        jdbc.update("UPDATE rate_limit_logs SET user_agents = ?, paths = ? WHERE ip_address = '203.0.113.77'",
                "28950\tpython-requests/2.32.3\n104\tcurl/8.5.0", "18200\t/boards/free\n9400\t/boards/free/{id}\n1210\t/search".replace("{id}", "8812"));

        // User-Agents of the statistics and where they came from; the ids are for the screen's address.
        Object[][] agents = {{"Mozilla/5.0 AppleWebKit/537.36 (KHTML, like Gecko; compatible; GPTBot/1.4; +https://openai.com/gptbot)",
                "203.0.113.7", 702, "203.0.113.22", 511, "203.0.113.41", 388, "198.51.100.9", 64, "192.0.2.8", 12},
                {"python-requests/2.32.3", "203.0.113.77", 4289, "198.51.100.5", 21}, {"Mozilla/4.0 (compatible; MSIE 5.5; Windows 95)", "192.0.2.44", 6}};
        for (int i = 0; i < agents.length; i++) {
            var agent = agents[i];
            var hash = com.javaboard.domain.common.Sha256.hex((String) agent[0]);
            int requests = 0;
            for (int j = 1; j < agent.length; j += 2) {
                requests += (Integer) agent[j + 1];
                jdbc.update("INSERT INTO user_agent_ip_stats (stat_date, agent_hash, ip_address, request_count, blocked_count, first_seen_at, last_seen_at) "
                        + "VALUES (?, ?, ?, ?, 0, ?, ?)", now.toLocalDate(), hash, agent[j], agent[j + 1], now.minusHours(9), now.minusMinutes(3L * j));
            }
            jdbc.update("INSERT INTO user_agent_daily_stats (id, stat_date, agent_hash, user_agent, request_count, blocked_count) VALUES (?, ?, ?, ?, ?, 0)",
                    900_001 + i, now.toLocalDate(), hash, agent[0], requests);
        }

        // Slow query records: cancelled ones and slow ones, of screens and of a scheduled job.
        long tester = userRepository.findByUsername("hong01").orElseThrow().getId();
        Object[][] slowQueries = {
                {"STATEMENT_TIMEOUT", 30000, "GET /search", tester, "select a.id, a.title from articles a where a.title like ? order by a.id desc", 11},
                {"LOCK_TIMEOUT", 10000, "POST /boards/free/8812/comments", tester, "update articles set comment_count = comment_count + 1 where id = ?", 60},
                {"SLOW", 7400, "GET /boards/free", null, "select a.id, a.title, a.created_at from articles a where a.board_id = ? order by a.id desc", 200},
                {"STATEMENT_TIMEOUT", 30000, "정기 작업: 게시판 글 수 다시 세기", null, "select a.board_id, count(*) from articles a group by a.board_id", 900},
                {"SLOW", 5300, "GET /my/activity", tester, "select c.id, c.article_id from article_comments c where c.user_id = ? order by c.id desc", 1300}};
        for (var query : slowQueries) {
            jdbc.update("INSERT INTO slow_query_logs (kind, duration_ms, origin, user_id, statement, created_at) VALUES (?, ?, ?, ?, ?, ?)",
                    query[0], query[1], query[2], query[3], query[4], now.minusMinutes((Integer) query[5]));
        }

        // Mail request records: an address that keeps asking for a password, and members who asked once.
        Object[][] mails = {{"PASSWORD_RESET", "NO_MEMBER", null, "203.0.113.77", 14}, {"PASSWORD_RESET", "NO_MEMBER", null, "203.0.113.77", 16},
                {"PASSWORD_RESET", "NO_MEMBER", null, "203.0.113.77", 21}, {"FIND_USERNAME", "SENT", tester, "198.51.100.23", 95},
                {"VERIFY_EMAIL", "SENT", tester, "198.51.100.23", 180}, {"PASSWORD_RESET", "SENT", tester, "198.51.100.23", 1700},
                {"VERIFY_EMAIL", "BOUNCED", null, "203.0.113.77", 31, "NO_ADDRESS", "throwaway.example"},
                {"VERIFY_EMAIL", "BOUNCED", null, "192.0.2.10", 240, "MAILBOX_FULL", "example.com"},
                {"VERIFY_EMAIL", "BOUNCED", null, "203.0.113.77", 1500, "NO_ADDRESS", "throwaway.example"}};
        for (var mail : mails) {
            jdbc.update("INSERT INTO mail_request_logs (kind, result, attempts, user_id, email_hash, ip_address, created_at, failure, email_domain) "
                            + "VALUES (?, ?, 1, ?, ?, ?, ?, ?, ?)",
                    mail[0], mail[1], mail[2], com.javaboard.service.mailrequest.MailRequests.emailHash("sample@example.com"), mail[3],
                    now.minusMinutes((Integer) mail[4]), mail.length > 5 ? mail[5] : null, mail.length > 5 ? mail[6] : null);
        }

        // Mailings: one booked, and those that ended one way or another.
        Object[][] mailings = {{"NOTICE", "NOTIFICATION", "[공지] 새벽 서버 점검 안내", "SCHEDULED", -3, 0, 0}, {"NOTICE", "NOTIFICATION", "새해 인사", "DONE", 2, 1840, 0},
                {"MARKETING", "MESSAGE", "(광고) 연말 경품 이벤트", "DONE", 11, 702, 4}, {"NOTICE", "MESSAGE", "정기 모임 안내", "CANCELED", 15, 0, 0},
                {"MARKETING", "NOTIFICATION", "(광고) 가을 할인", "STOPPED", 40, 204, 2}};
        for (var mailing : mailings) {
            var at = now.minusDays((Integer) mailing[4]).withHour(10).withMinute(0);
            jdbc.update("INSERT INTO marketing_campaigns (kind, channel, audience, title, content, content_doc, status, send_at, last_user_id, "
                            + "sent_count, failed_count, unsubscribe_key, finished_at, recalled_count, created_at, updated_at) "
                            + "VALUES (?, ?, 'ALL', ?, '본문', '{\"type\":\"doc\",\"content\":[]}', ?, ?, 0, ?, ?, 'sample', ?, 0, ?, ?)",
                    mailing[0], mailing[1], mailing[2], mailing[3], at, mailing[5], mailing[6],
                    mailing[3].equals("SCHEDULED") ? null : at.plusMinutes(4), now, now);
        }

        // AI connector (MCP): both addresses open and a month of calls by members, an address and boards.
        siteSettings().set("mcp.guest_enabled", "true");
        siteSettings().set("mcp.member_enabled", "true");
        var month = now.toLocalDate().withDayOfMonth(1);
        Object[][] calls = {{"hong01", null, "free", 132}, {"minji", null, "qna", 41}, {null, "198.51.100.23", "free", 870},
                {null, "198.51.100.23", "notice", 214}, {null, "192.0.2.10", "free", 18}};
        for (var call : calls) {
            Long user = call[0] == null ? null
                    : jdbc.queryForObject("SELECT id FROM users WHERE username = ?", Long.class, call[0]);
            long board = jdbc.queryForObject("SELECT id FROM boards WHERE code = ?", Long.class, call[2]);
            jdbc.update("INSERT INTO mcp_usage (usage_month, user_id, ip_address, board_id, calls, created_at, updated_at) "
                    + "VALUES (?, ?, ?, ?, ?, ?, ?)", month, user, call[1], board, call[3], now, now);
        }

        var image = uploadFile("/api/admin/banners/images", ADMIN, PASSWORD, "banner.png", "image/png", bannerImage());
        assertThat(image.statusCode()).as(image.body()).isLessThan(300);
        eventBanner = id(api("POST", "/api/admin/banners", """
                {"groupIds":[%d,%d],"name":"가입 이벤트","type":"IMAGE","imageFile":"%s","imageAlt":"가입 이벤트",
                 "linkUrl":"https://example.com/event","openInNewWindow":true,"device":"ALL","sortOrder":0,"share":80,
                 "startsAt":"%sT00:00","endsAt":"%sT00:00"}"""
                .formatted(bannerGroup, sidebarGroup, JsonPath.parse(image.body()).read("$.imageFile", String.class),
                        now.toLocalDate().minusDays(9), now.toLocalDate().plusDays(21))));
        int[][] seen = {{512, 21}, {498, 18}, {530, 24}, {301, 9}, {287, 11}, {544, 26}, {561, 22}, {539, 19}, {552, 27}, {260, 12}};
        for (int day = 0; day < seen.length; day++) {
            String insert = "INSERT INTO banner_daily_stats (banner_id, stat_date, slot, impressions, clicks, banner_group_id, group_name) "
                    + "VALUES (?, ?, ?, ?, ?, ?, ?)";
            var date = now.toLocalDate().minusDays(9 - day);
            jdbc.update(insert, eventBanner, date, "HOME_TOP", seen[day][0], seen[day][1], bannerGroup, "메인 광고");
            jdbc.update(insert, eventBanner, date, "BOARD_TOP", seen[day][0] * 3 / 5, seen[day][1] / 3, bannerGroup, "메인 광고");
        }
        // One in each state of the list's buttons: shown now, booked, over.
        addBanner(bannerGroup, "겨울 할인", "winter", null, null);
        addBanner(bannerGroup, "새해 인사", "new-year", now.toLocalDate().plusDays(7), now.toLocalDate().plusDays(21));
        addBanner(bannerGroup, "가을 할인", "autumn", now.toLocalDate().minusDays(75), now.toLocalDate().minusDays(45));
    }

    private void addBanner(long group, String name, String address, LocalDate from, LocalDate to) throws IOException, InterruptedException {
        var image = uploadFile("/api/admin/banners/images", ADMIN, PASSWORD, address + ".png", "image/png", bannerImage());
        api("POST", "/api/admin/banners", """
                {"groupIds":[%d],"name":"%s","type":"IMAGE","imageFile":"%s","imageAlt":"%2$s",
                 "linkUrl":"https://example.com/%s","openInNewWindow":true,"device":"ALL","sortOrder":1,"share":20,
                 "startsAt":%s,"endsAt":%s}"""
                .formatted(group, name, JsonPath.parse(image.body()).read("$.imageFile", String.class), address, start(from), start(to)));
    }

    /** The start of a day as the API takes it, or none. */
    private static String start(LocalDate day) {
        return day == null ? "null" : "\"" + day.atStartOfDay() + "\"";
    }

    /** The page beside a banner form, once loaded: while the next one loads, the one before is still there and then goes. */
    private FrameLocator bannerPreview() {
        return page.frameLocator("#banner-preview-screen:not([aria-busy]) iframe:last-child");
    }

    @Test
    void captureTheAdminScreens() throws Exception {
        visitNow();
        signIn();
        siteSettings().set("analytics.script", "G-ABCDE12345"); // The steps are done in their order; off again for the other pictures.
        go("/admin/google-analytics");
        page.locator("#connect").click(); // The stand-in allows at once and sends the browser back.
        page.locator("#property-form input[value='" + FakeAnalyticsServer.PROPERTY + "']").check();
        shoot("google-analytics-setup");
        siteSettings().set("analytics.script", "");
        siteSettings().set("mail.first", "resend");
        siteSettings().set("mail.second", "brevo");
        siteSettings().set("analytics.property_id", FakeAnalyticsServer.PROPERTY);
        for (var menu : MENUS) {
            go(menu[1]);
            page.waitForLoadState();
            shoot(menu[0]);
        }
        go("/admin/banner-stats?banner=" + eventBanner);
        shoot("banner-stats-one");

        go("/admin/banner-groups");
        page.locator(".look-group").first().click();
        page.frameLocator("#look-preview-screen:not([aria-busy]) iframe:last-child").locator(".place-chosen img").waitFor();
        page.waitForTimeout(500);
        page.screenshot(new Page.ScreenshotOptions().setPath(IMAGES.resolve("banner-group-look.png")));
        page.locator("#look-dialog [data-close]").click();
        page.locator(".edit-group").first().click();
        bannerPreview().locator(".place-draft").waitFor();
        page.waitForTimeout(500);
        page.screenshot(new Page.ScreenshotOptions().setPath(IMAGES.resolve("banner-group-new.png")));
        page.locator(".slot-owner:visible").click(); // The place the other group has.
        page.waitForTimeout(300);
        page.screenshot(new Page.ScreenshotOptions().setPath(IMAGES.resolve("banner-group-taken.png")));
        page.locator(".ask-box button:text-is('닫기')").click();
        closeDialog();
        page.locator(".edit-group").first().click();
        bannerPreview().locator(".place-gap[data-row='1'][data-side=WIDE]").click();
        page.waitForTimeout(500);
        page.screenshot(new Page.ScreenshotOptions().setPath(IMAGES.resolve("banner-group-home.png")));
        go("/admin/site-decorations");
        page.locator(".edit-decoration").first().click();
        page.frameLocator("#decoration-screen iframe:last-child").locator(".side-pictures .is-right img").waitFor();
        page.waitForTimeout(500);
        page.screenshot(new Page.ScreenshotOptions().setPath(IMAGES.resolve("site-decoration-edit.png")));
        go("/admin/banners");
        page.locator(".edit-banner").first().click();
        bannerPreview().locator(".place-draft").first().waitFor();
        page.waitForTimeout(500);
        page.screenshot(new Page.ScreenshotOptions().setPath(IMAGES.resolve("banner-new.png")));
        page.locator("#banner-submit").click();
        page.locator("#banner-dialog .site-toast").waitFor(); // Saved, and still open.
        var told = page.locator("#banner-dialog .site-toast").boundingBox(); // Above the buttons, over the form.
        var buttons = page.locator("#banner-dialog .admin-dialog-actions").boundingBox();
        page.screenshot(new Page.ScreenshotOptions().setPath(IMAGES.resolve("banner-saved.png"))
                .setClip(buttons.x, told.y - 16,
                        Math.max(buttons.x + buttons.width, told.x + told.width + 16) - buttons.x,
                        buttons.y + buttons.height - told.y + 16));
        closeDialog();
        page.locator(".is-arrived").waitFor(); // The list was loaded again.
        go("/admin/boards");
        openDialog("tr:has-text('자유게시판') .edit-board", "board-edit");
        page.locator(".edit-board").first().click();
        page.locator("dialog[open] button[data-tab=view]").click();
        page.locator("dialog[open] input[name=useCollection]").scrollIntoViewIfNeeded();
        page.waitForTimeout(300);
        page.screenshot(new Page.ScreenshotOptions().setPath(IMAGES.resolve("board-edit-collection.png")));
        closeDialog();
        openDialog("tr:has-text('자유게시판') .edit-acl", "board-acl");
        // Turned on for the picture only: what is written there is shown only then.
        openTurnedOn(".edit-points", "board-points", "#points-enabled");
        openTurnedOn(".edit-write-texts", "board-write-texts", "#write-template-enabled");

        go("/admin/members");
        openDialog(".edit-info", "member-edit");
        openDialog(".toggle-status[data-next=BLOCKED]", "member-block");

        go("/admin/points");
        page.locator(".undo-grant").first().click();
        page.locator("#grant-balance:not(:empty)").waitFor();
        openedDialog("points-grant");

        go("/admin/settings");
        for (var tab : List.of(new String[]{"회원", "settings-member"}, new String[]{"스로틀링", "settings-rate-limits"},
                new String[]{"앱", "settings-app"})) {
            page.locator("#setting-tabs button:text-is('" + tab[0] + "')").click();
            page.evaluate("window.scrollTo(0, 0)");
            shoot(tab[1]);
        }
        captureTheSiteCollections();
    }

    /** Last: what it turns on is not in the other pictures. */
    private void captureTheSiteCollections() throws Exception {
        jdbc.update("UPDATE boards SET use_collection = true WHERE code IN ('free', 'qna')");
        siteSettings().set("site.collection_enabled", "true");
        for (var manager : List.of("hong01", "minji")) {
            api("POST", "/api/admin/site-collections/managers", "{\"member\":\"" + manager + "\"}");
        }
        openPage(new Browser.NewContextOptions().setViewportSize(1440, 900));
        go("/login");
        page.locator("#username").fill("hong01");
        page.locator("#password").fill(PASSWORD);
        page.locator("#password").press("Enter");
        page.waitForURL(url -> !url.contains("/login"));
        go("/my/moum/find");
        for (var title : List.of("가입 인사드립니다", "주말 모임 장소 추천해 주세요")) {
            page.locator("button[aria-label='" + title + " 모음에 넣기']").click();
            page.locator(".found-post:has-text('" + title + "'):has-text('실림')").waitFor();
        }
        page.locator("#collection-open").click();
        go("/my/moum");
        shoot("my-site-collection");
        signIn();
        go("/admin/site-collections");
        shoot("site-collections");
    }

    @Autowired
    private com.javaboard.service.presence.LiveVisitors liveVisitors;

    @Autowired
    private com.javaboard.repository.analytics.DailyVisitStatRepository dailyVisitStats;

    /** People, a robot and an AI app on the site now, for the current visitors card and list. */
    private void visitNow() throws Exception {
        var today = java.time.LocalDate.now(storageTimeZone.zone());
        int[] visitors = {320, 580, 610, 890, 840, 820, 870, 910, 600, 570, 860, 900, 830, 850};
        for (int ago = 0; ago < visitors.length; ago++) {
            jdbc.update("DELETE FROM daily_visit_stats WHERE stat_date = ?", today.minusDays(ago));
            dailyVisitStats.save(new com.javaboard.domain.analytics.DailyVisitStat(today.minusDays(ago), (long) visitors[ago],
                    visitors[ago] / 5L));
        }
        String windows = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/143.0 Safari/537.36";
        String galaxy = "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) SamsungBrowser/28.0 Chrome/130.0 Mobile Safari/537.36";
        String iphone = "Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.0 Mobile/15E148 Safari/604.1";
        String app = "Dart/3.10 (dart:io)";
        var request = new org.springframework.mock.web.MockHttpServletRequest("GET", "/");
        request.setRemoteAddr("203.0.113.8");
        request.addHeader("User-Agent", "Mozilla/5.0 (compatible; Googlebot/2.1; +http://www.google.com/bot.html)");
        request.setAttribute(org.springframework.web.servlet.HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE, "/boards/{code}");
        liveVisitors.visit(request, null);
        visit(memberClient("jiwoo"), "/my/profile", galaxy);
        visit(HttpClient.newHttpClient(), "/", iphone);
        send(request("/mcp/guest").header("Content-Type", "application/json").setHeader("User-Agent", "claude/1.0")
                .POST(java.net.http.HttpRequest.BodyPublishers.ofString("""
                        {"jsonrpc":"2.0","id":1,"method":"tools/call","params":{"name":"list_boards","arguments":{}}}""")));
        visit(HttpClient.newHttpClient(), "/boards/free", windows);
        send(request("/api/v1/home").setHeader("User-Agent", app).header("X-App-Platform", "android").GET());
        send(request("/api/v1/messages").setHeader("User-Agent", app).header("X-App-Platform", "ios")
                .header("Authorization", "Bearer " + appToken("minji", PASSWORD)).GET());
        visit(memberClient("hong01"), "/", windows);
    }

    private void visit(HttpClient client, String path, String userAgent) throws Exception {
        client.send(htmlRequest(path).setHeader("User-Agent", userAgent).GET().build(),
                java.net.http.HttpResponse.BodyHandlers.discarding());
    }

    @Test
    void captureTheLoginPage() {
        openPage(new Browser.NewContextOptions().setViewportSize(1440, 900));
        go("/admin/login");
        shoot("login");
    }

    private void signIn() {
        openPage(new Browser.NewContextOptions().setViewportSize(1440, 900));
        go("/admin/login");
        page.locator("#username").fill(ADMIN);
        page.locator("#password").fill(PASSWORD);
        page.locator("button[type=submit]").click();
        page.waitForURL("**/admin/dashboard");
    }

    /** Opens {@code path} on 127.0.0.1, so the screens show an IPv4 address as the server records in production. */
    private void go(String path) {
        page.navigate("http://127.0.0.1:" + port + path);
    }

    /** Opens the first row's dialog of {@code button}, saves the screen and closes it with Escape. */
    private void openDialog(String button, String name) {
        page.locator(button).first().click();
        page.locator("dialog[open]").first().waitFor();
        openedDialog(name);
    }

    private void openTurnedOn(String button, String name, String onOff) {
        page.locator(button).first().click();
        page.locator(onOff).check();
        page.waitForTimeout(300);
        page.screenshot(new Page.ScreenshotOptions().setPath(IMAGES.resolve(name + ".png")));
        page.locator(onOff).uncheck();
        closeDialog();
    }

    private void openedDialog(String name) {
        page.waitForTimeout(300);
        page.screenshot(new Page.ScreenshotOptions().setPath(IMAGES.resolve(name + ".png")));
        closeDialog();
    }

    private void closeDialog() {
        page.keyboard().press("Escape");
        page.locator("dialog[open]").waitFor(new com.microsoft.playwright.Locator.WaitForOptions()
                .setState(com.microsoft.playwright.options.WaitForSelectorState.DETACHED).setTimeout(2000));
    }

    /**
     * Saves the page, whole unless it is much taller than the window (the settings list): then only its top. The OTP QR
     * code and setup key are covered, as in any picture of a real screen.
     */
    private void shoot(String name) {
        if (page.locator("#popup-preview-screen").count() > 0) { // The popup form's preview is drawn after the page.
            page.frameLocator("#popup-preview-screen iframe").locator("#site-header").waitFor();
            page.waitForTimeout(300);
        }
        // The bar at the bottom of the window would lie across the middle of a picture of the whole page.
        page.evaluate("document.querySelectorAll('.admin-page-actions').forEach(bar => bar.style.position = 'static')");
        // The pictures are taken on H2; a site has PostgreSQL there.
        page.evaluate("""
                () => document.querySelectorAll('.status-database').forEach(version => {
                    version.parentElement.firstChild.textContent = 'PostgreSQL ';
                    version.textContent = '19.0';
                    document.querySelector('.status-database-started').textContent = '2026-12-24 09:15:02에 켜짐';
                })""");
        boolean tall = (Boolean) page.evaluate("document.documentElement.scrollHeight > 2.1 * window.innerHeight");
        page.screenshot(new Page.ScreenshotOptions().setPath(IMAGES.resolve(name + ".png")).setFullPage(!tall)
                .setMask(List.of(page.locator(".otp-qr img, .otp-secret"))).setMaskColor("#cbd5e1"));
    }

    private String api(String method, String path, String body) throws IOException, InterruptedException {
        var response = sendJson(method, path, ADMIN, PASSWORD, body);
        assertThat(response.statusCode()).as(path + " " + response.body()).isLessThan(300);
        return response.body();
    }

    /** Everyone sees and reads, members write, and these members look after it. */
    private void givenTo(String type, long key, String... usernames) throws Exception {
        var grants = new ArrayList<>(List.of(grant("LEVEL", "1", "LIST"), grant("LEVEL", "1", "READ"), grant("LEVEL", "1", "DOWNLOAD"),
                grant("LEVEL", "2", "WRITE"), grant("LEVEL", "2", "REPLY"), grant("LEVEL", "2", "COMMENT")));
        for (var username : usernames) {
            for (var permission : new String[]{"LIST", "READ", "WRITE", "REPLY", "COMMENT", "DOWNLOAD", "MANAGE"}) {
                grants.add(grant("USER", String.valueOf(members().id(username)), permission));
            }
        }
        api("PUT", "/api/admin/acl/" + type + "/" + key, "{\"grants\":[" + String.join(",", grants) + "]}");
    }

    private static String grant(String type, String key, String permission) {
        return "{\"subjectType\":\"" + type + "\",\"subjectKey\":\"" + key + "\",\"permission\":\"" + permission + "\"}";
    }

    private static long id(String body) {
        return JsonPath.parse(body).read("$.id", Long.class);
    }

    private HttpClient memberClient(String username) throws IOException, InterruptedException {
        var client = browser();
        loginMember(client, username, PASSWORD);
        return client;
    }

    /** A 728×90 banner with a colour and a line of text, so the banner list shows a real picture. */
    private static byte[] bannerImage() throws IOException {
        return picture("JOIN EVENT", new Color(79, 70, 229), Color.WHITE, 728, 260);
    }

    private static byte[] picture(String text, Color background, Color ink, int width, int textX) throws IOException {
        var image = new BufferedImage(width, 90, BufferedImage.TYPE_INT_RGB);
        var g = image.createGraphics();
        g.setColor(background);
        g.fillRect(0, 0, width, 90);
        g.setColor(ink);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 32));
        g.drawString(text, textX, 58);
        g.dispose();
        var out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        return out.toByteArray();
    }

    /** Red lanterns on their strings, on nothing: a holiday picture. */
    private static byte[] lanterns(int width, int height, int count) throws IOException {
        var image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        var g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        int step = width / count;
        int size = Math.min(step, height) / 2;
        for (int i = 0; i < count; i++) {
            int middle = step * i + step / 2;
            int top = (i % 2 + 1) * (height - size) / 3;
            g.setColor(new Color(180, 83, 9));
            g.fillRect(middle - 1, 0, 3, top);
            g.setColor(new Color(220, 38, 38));
            g.fillOval(middle - size / 2, top, size, size);
        }
        g.dispose();
        var out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        return out.toByteArray();
    }
}
