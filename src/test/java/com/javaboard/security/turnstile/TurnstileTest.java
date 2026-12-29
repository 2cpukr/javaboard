package com.javaboard.security.turnstile;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.service.board.skin.GuestInquiryBoardSkin;
import com.javaboard.service.traffic.BusyTimes;
import com.javaboard.support.FakeTurnstileServer;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.net.CookieManager;
import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

/**
 * Cloudflare Turnstile: off until switched on with both keys; then the chosen places (the whole site on a first visit,
 * sign-in, writing) send an IP and browser without a pass to /challenge, which asks Cloudflare (here a stand-in
 * server), gives a pass cookie and goes back; refused tokens are asked again; an unreachable Cloudflare lets the
 * visitor through with a short pass where administrators allow it and asks to try again later elsewhere (sign-up and
 * administrator sign-in by default), all recorded; search engines go through the site-wide check; while the
 * site is busy first visits are checked without being chosen; the secret key never leaves the
 * server. Usernames start with "tsl-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class TurnstileTest extends BoardWebTest {

    private static final String ADMIN = "tsl-admin";
    private static final String SECRET = "test-secret-key";
    private static final FakeTurnstileServer CLOUDFLARE = new FakeTurnstileServer(SECRET);

    @Autowired
    private AdminUserRepository adminUserRepository;

    @MockitoSpyBean
    private BusyTimes busyTimes;

    private Board board;

    @DynamicPropertySource
    static void verifyUrl(DynamicPropertyRegistry registry) {
        registry.add("javaboard.turnstile.verify-url", CLOUDFLARE::verifyUrl);
    }

    @AfterAll
    void stopCloudflare() {
        CLOUDFLARE.stop();
    }

    @BeforeAll
    void seed() {
        members(Map.of("tsl-writer", "확인쓴이"));
        grantAllAdminMenus(adminUserRepository.save(new AdminUser(userRepository.save(
                new User(ADMIN, passwordEncoder.encode(PASSWORD))), AdminRole.ADMIN)));
        board = board(openGroup("tsl_group", "확인 그룹"), "tsl_board", "확인 게시판", true);
        set(TurnstileSettings.SITE_KEY_KEY, "test-site-key");
        set(TurnstileSettings.SECRET_KEY_KEY, SECRET);
        siteSettings().keep(TurnstileSettings.ENABLED_KEY, TurnstileSettings.PLACES_KEY, TurnstileSettings.PASS_HOURS_KEY,
                TurnstileSettings.SITE_WHEN_BUSY_KEY,
                TurnstileSettings.EXEMPT_AGENTS_KEY, TurnstileSettings.FAIL_OPEN_PLACES_KEY, TurnstileSettings.FAIL_OPEN_MINUTES_KEY);
    }

    private void set(String key, String value) {
        siteSettings().set(key, value);
    }

    private void on(String places) {
        set(TurnstileSettings.PLACES_KEY, places);
        set(TurnstileSettings.ENABLED_KEY, "true");
    }

    private void off() {
        set(TurnstileSettings.ENABLED_KEY, "false");
    }

    private HttpResponse<String> getAs(HttpClient client, String path, String agent) throws Exception {
        return client.send(htmlRequest(path).setHeader(HttpHeaders.USER_AGENT, agent).GET().build(),
                HttpResponse.BodyHandlers.ofString());
    }

    /** Passes the check on the challenge page with the given token; returns the answer to the post. */
    private HttpResponse<String> challenge(HttpClient client, String next, String token) throws Exception {
        return challenge(client, next, token, false);
    }

    private HttpResponse<String> challenge(HttpClient client, String next, String token, boolean strict) throws Exception {
        var fields = new LinkedHashMap<String, String>();
        fields.put("next", next);
        fields.put("cf-turnstile-response", token);
        if (strict) {
            fields.put("strict", "true");
        }
        return submitForm(client, "/challenge?next=" + next + (strict ? "&strict=1" : ""), "/challenge", fields);
    }

    @Test
    void theWholeSiteIsCheckedOnTheFirstVisitOnly() throws Exception {
        try {
            off();
            assertThat(get(browser(), "/").statusCode()).as("off").isEqualTo(200);
            on("SITE");
            var visitor = browser();
            assertThat(location(get(visitor, "/search?q=x"))).isEqualTo("/challenge?next=/search?q=x");
            var check = get(visitor, "/challenge?next=/");
            assertThat(check.body()).contains("class=\"cf-turnstile\"", "data-sitekey=\"test-site-key\"",
                    "src=\"https://challenges.cloudflare.com/turnstile/v0/api.js\"", "site-ui/challenge-");
            assertThat(check.headers().firstValue("Content-Security-Policy").orElseThrow())
                    .contains("script-src 'self' https://challenges.cloudflare.com", "frame-src 'self' https://challenges.cloudflare.com");
            assertThat(check.body()).doesNotContain(SECRET);

            var refused = challenge(visitor, "/", "wrong");
            assertThat(refused.statusCode()).isEqualTo(200);
            assertThat(refused.body()).contains("challenge-failed");
            assertThat(lastAudit("TURNSTILE_FAILURE")).isNotNull();

            var passed = challenge(visitor, "/", "good");
            assertThat(location(passed)).isEqualTo("/");
            assertThat(passed.headers().allValues(HttpHeaders.SET_COOKIE)).anyMatch(cookie -> cookie.startsWith("JB_HUMAN="));
            assertThat(get(visitor, "/").statusCode()).isEqualTo(200);
            assertThat(get(visitor, "/boards/tsl_board").statusCode()).isEqualTo(200);
            assertThat(location(getAs(visitor, "/", "Another-Browser"))).as("another browser").startsWith("/challenge");

            assertThat(getAs(browser(), "/", "Mozilla/5.0 (compatible; Googlebot/2.1)").statusCode()).as("search engine").isEqualTo(200);
            assertThat(location(challenge(browser(), "https://evil.example/", "good"))).isEqualTo("/");
            assertThat(get(browser(), "/robots.txt").statusCode()).isEqualTo(200);
        } finally {
            off();
        }
    }

    @Test
    void visitorsAreCheckedByThemselvesWhileTheSiteIsBusy() throws Exception {
        try {
            on("LOGIN");
            var member = browser();
            assertThat(location(challenge(member, "/login", "good"))).isEqualTo("/login");
            submitLogin(member, "tsl-writer", PASSWORD);
            member = withoutPass(member);
            assertThat(get(browser(), "/").statusCode()).as("not busy").isEqualTo(200);

            when(busyTimes.busyWithin(TurnstileGate.AFTER_BUSY)).thenReturn(true);
            var visitor = browser();
            assertThat(location(get(visitor, "/boards/tsl_board"))).isEqualTo("/challenge?next=/boards/tsl_board");
            assertThat(location(challenge(visitor, "/boards/tsl_board", "good"))).isEqualTo("/boards/tsl_board");
            assertThat(get(visitor, "/boards/tsl_board").statusCode()).as("asked once").isEqualTo(200);
            assertThat(get(member, "/boards/tsl_board").statusCode()).as("a member is not asked").isEqualTo(200);
            assertThat(getAs(browser(), "/", "Mozilla/5.0 (compatible; Googlebot/2.1)").statusCode()).as("search engine").isEqualTo(200);
            assertThat(get(browser(), "/robots.txt").statusCode()).isEqualTo(200);
            var outage = browser();
            assertThat(location(challenge(outage, "/", "down"))).isEqualTo("/");
            assertThat(get(outage, "/").statusCode()).as("Cloudflare unreachable: the short pass").isEqualTo(200);

            on("SITE");
            assertThat(location(get(browser(), "/"))).as("chosen for good").startsWith("/challenge");
            assertThat(get(member, "/").statusCode()).as("chosen for good, a member is not asked either").isEqualTo(200);
            on("SITE_ALL");
            assertThat(location(get(browser(), "/"))).as("everyone").startsWith("/challenge");
            assertThat(location(get(member, "/"))).as("everyone, without strict").isEqualTo("/challenge?next=/");
            on("LOGIN");
            set(TurnstileSettings.SITE_WHEN_BUSY_KEY, "false");
            assertThat(get(browser(), "/").statusCode()).as("switched off").isEqualTo(200);
            set(TurnstileSettings.SITE_WHEN_BUSY_KEY, "true");
            off();
            assertThat(get(browser(), "/").statusCode()).as("Turnstile off").isEqualTo(200);
        } finally {
            off();
        }
    }

    /** The same signed-in browser once its pass is gone. */
    private static HttpClient withoutPass(HttpClient client) {
        ((CookieManager) client.cookieHandler().orElseThrow()).getCookieStore().getCookies().stream()
                .filter(cookie -> TurnstilePass.COOKIE.equals(cookie.getName())).toList()
                .forEach(cookie -> ((CookieManager) client.cookieHandler().orElseThrow()).getCookieStore().remove(null, cookie));
        return client;
    }

    @Test
    void anUnreachableCloudflareLetsTheVisitorThroughForMinutesOnly() throws Exception {
        try {
            on("SITE");
            var visitor = browser();
            var through = challenge(visitor, "/", "down");
            assertThat(location(through)).isEqualTo("/");
            assertThat(through.headers().allValues(HttpHeaders.SET_COOKIE))
                    .anyMatch(cookie -> cookie.startsWith("JB_HUMAN=") && cookie.contains(".L.") && cookie.contains("Max-Age=600"));
            assertThat(String.valueOf(lastAudit("TURNSTILE_UNAVAILABLE"))).contains("turnstile=unavailable,limited");
            assertThat(get(visitor, "/").statusCode()).isEqualTo(200);
        } finally {
            off();
        }
    }

    @Test
    void signUpAndAdministratorSignInAskToTryAgainWhileCloudflareIsUnreachable() throws Exception {
        try {
            on("SITE,REGISTER,ADMIN_LOGIN");
            var visitor = browser();
            assertThat(location(challenge(visitor, "/", "down"))).as("the short pass for the site").isEqualTo("/");
            assertThat(get(visitor, "/").statusCode()).isEqualTo(200);
            assertThat(location(get(visitor, "/register"))).as("the short pass is not enough to sign up")
                    .isEqualTo("/challenge?next=/register&strict=1");
            assertThat(location(get(visitor, "/register/social"))).isEqualTo("/challenge?next=/register/social&strict=1");
            var check = get(visitor, "/challenge?next=/register&strict=1");
            assertThat(check.statusCode()).as("no loop back to the sign-up page").isEqualTo(200);
            assertThat(check.body()).contains("name=\"strict\" value=\"true\"");

            var later = challenge(visitor, "/register", "down", true);
            assertThat(later.statusCode()).isEqualTo(200);
            assertThat(later.body()).contains("challenge-unavailable", "잠시 후 다시 시도");
            assertThat(later.headers().allValues(HttpHeaders.SET_COOKIE)).noneMatch(cookie -> cookie.startsWith("JB_HUMAN="));
            assertThat(String.valueOf(lastAudit("TURNSTILE_UNAVAILABLE"))).contains("turnstile=unavailable,blocked");
            assertThat(location(get(visitor, "/register"))).isEqualTo("/challenge?next=/register&strict=1");

            var admin = browser();
            assertThat(location(challenge(admin, "/", "down"))).isEqualTo("/");
            assertThat(location(get(admin, "/admin/login"))).isEqualTo("/challenge?next=/admin/login&strict=1");
            assertThat(location(submitForm(admin, "/challenge?next=/admin/login&strict=1", "/admin/login",
                    Map.of("username", ADMIN, "password", PASSWORD)))).isEqualTo("/challenge?next=/admin/login&strict=1");

            assertThat(location(challenge(visitor, "/register", "good", true))).as("a real pass").isEqualTo("/register");
            assertThat(get(visitor, "/register").statusCode()).isEqualTo(200);

            set(TurnstileSettings.FAIL_OPEN_PLACES_KEY, "SITE,REGISTER");
            var allowed = browser();
            assertThat(location(get(allowed, "/register"))).as("administrators may let sign-up through")
                    .isEqualTo("/challenge?next=/register");
            assertThat(location(challenge(allowed, "/register", "down"))).isEqualTo("/register");
            assertThat(get(allowed, "/register").statusCode()).isEqualTo(200);
        } finally {
            set(TurnstileSettings.FAIL_OPEN_PLACES_KEY, TurnstileSettings.DEFAULT_FAIL_OPEN_PLACES);
            off();
        }
    }

    @Test
    void signInAndWritingAreCheckedWhenChosen() throws Exception {
        try {
            on("LOGIN,ADMIN_LOGIN,FIND_ACCOUNT");
            var visitor = browser();
            assertThat(get(visitor, "/").statusCode()).as("the site itself is not chosen").isEqualTo(200);
            assertThat(location(get(visitor, "/login"))).isEqualTo("/challenge?next=/login");
            assertThat(location(get(visitor, "/find-id"))).isEqualTo("/challenge?next=/find-id");
            assertThat(location(get(visitor, "/find-password"))).isEqualTo("/challenge?next=/find-password");
            // The CSRF token comes from the check page's form (the sign-in pages themselves send to the check).
            assertThat(location(submitForm(visitor, "/challenge?next=/login", "/login",
                    Map.of("username", "tsl-writer", "password", PASSWORD)))).isEqualTo("/challenge?next=/login");
            var admin = browser();
            assertThat(location(submitForm(admin, "/challenge?next=/admin/login", "/admin/login",
                    Map.of("username", ADMIN, "password", PASSWORD)))).isEqualTo("/challenge?next=/admin/login&strict=1");
            assertThat(location(challenge(visitor, "/login", "good"))).startsWith("/login");
            assertThat(location(submitLogin(visitor, "tsl-writer", PASSWORD))).isEqualTo("/");

            off();
            long post = write(member("tsl-writer"), board, "확인 전 글", "내용");
            on("WRITE");
            var fresh = member("tsl-writer");
            assertThat(location(get(fresh, "/boards/tsl_board/write"))).isEqualTo("/challenge?next=/boards/tsl_board/write");
            var commentBox = "/boards/tsl_board/" + post + "#comment-write";
            assertThat(page(fresh, "/boards/tsl_board/" + post)).contains("comment-check",
                    "/challenge?next=" + commentBox.replace("#", "%23") + "\"").doesNotContain("id=\"comment-form\"");
            assertThat(location(submitForm(fresh, "/challenge?next=" + commentBox.replace("#", "%23"), "/challenge",
                    Map.of("next", commentBox, "cf-turnstile-response", "good")))).isEqualTo(commentBox);
            assertThat(page(fresh, "/boards/tsl_board/" + post)).contains("id=\"comment-form\"");
        } finally {
            off();
        }
    }

    @Test
    void aVisitorsInquiryIsCheckedApartFromMembersWriting() throws Exception {
        var form = "/boards/tsl_desk/contact";
        var desk = board(openGroup("tsl_desk_group", "확인 문의 그룹"), "tsl_desk", "확인 문의", true);
        grantDefaults("BOARD", desk.getId());
        allow("BOARD", desk.getId(), AclPermission.WRITE, AclSubjectType.LEVEL, "1");
        jdbcTemplate.update("UPDATE boards SET skin = ?, secret_mode = 'ALWAYS', list_scope = 'OWN' WHERE id = ?",
                GuestInquiryBoardSkin.ID, desk.getId());
        try {
            off();
            var member = member("tsl-writer");
            on("GUEST_INQUIRY");
            var visitor = browser();
            assertThat(location(get(visitor, form))).as("a visitor").isEqualTo("/challenge?next=" + form);
            assertThat(location(submitForm(visitor, "/challenge?next=" + form, form, Map.of("title", "문의"))))
                    .as("sending without the pass").startsWith("/challenge?next=");
            assertThat(get(member, form).statusCode()).as("a member is not asked").isEqualTo(200);
            assertThat(get(member, "/boards/tsl_board/write").statusCode()).isEqualTo(200);
            assertThat(location(challenge(visitor, form, "good"))).isEqualTo(form);
            assertThat(get(visitor, form).statusCode()).as("not asked again").isEqualTo(200);

            var outage = browser();
            assertThat(location(challenge(outage, form, "down"))).as("let through while Cloudflare is down").isEqualTo(form);
            assertThat(get(outage, form).statusCode()).isEqualTo(200);

            on("WRITE");
            assertThat(get(browser(), form).statusCode()).as("members' writing leaves visitors alone").isEqualTo(200);
            assertThat(location(get(member, form))).as("a member's inquiry is writing").isEqualTo("/challenge?next=" + form);
        } finally {
            off();
        }
    }

    @Test
    void administratorsSetItUpOnTheBotBlockScreenWithoutTheSecretKeyComingBack() throws Exception {
        try {
            assertThat(page(adminClient(), "/admin/bot-block")).contains("id=\"turnstile-form\"", "저장됨")
                    .doesNotContain(SECRET);
            var body = """
                    {"enabled":true,"siteKey":"new-site-key","secretKey":"%s","places":["SITE","WRITE"],"passHours":12,
                     "exemptAgents":"Googlebot"}
                    """;
            var saved = sendJson("PUT", "/api/admin/bot-block/turnstile", ADMIN, PASSWORD, body.formatted(""));
            assertThat(saved.statusCode()).as(saved.body()).isEqualTo(200);
            assertThat(saved.body()).doesNotContain(SECRET);
            assertThat(JsonPath.<Boolean>read(saved.body(), "$.hasSecretKey")).isTrue();
            assertThat(JsonPath.<Boolean>read(saved.body(), "$.active")).isTrue();
            assertThat(jdbcTemplate.queryForObject("SELECT setting_value FROM site_settings WHERE setting_key = ?", String.class,
                    TurnstileSettings.SECRET_KEY_KEY)).as("an empty box keeps the key").isEqualTo(SECRET);
            assertThat(jdbcTemplate.queryForObject("SELECT setting_value FROM site_settings WHERE setting_key = ?", String.class,
                    TurnstileSettings.PLACES_KEY)).isEqualTo("WRITE,SITE");
            assertThat(setting(TurnstileSettings.FAIL_OPEN_PLACES_KEY)).as("left out, kept")
                    .isEqualTo(TurnstileSettings.DEFAULT_FAIL_OPEN_PLACES);
            assertThat(page(adminClient(), "/admin/bot-block")).contains("id=\"turnstile-fail-open-minutes\"", "turnstile-fail-open");

            assertThat(JsonPath.<Boolean>read(saved.body(), "$.siteWhenBusy")).as("on by default, left out here").isTrue();
            var calm = sendJson("PUT", "/api/admin/bot-block/turnstile", ADMIN, PASSWORD,
                    body.formatted("").replace("\"Googlebot\"", "\"Googlebot\",\"siteWhenBusy\":false"));
            assertThat(JsonPath.<Boolean>read(calm.body(), "$.siteWhenBusy")).as(calm.body()).isFalse();
            assertThat(setting(TurnstileSettings.SITE_WHEN_BUSY_KEY)).isEqualTo("false");

            var outage = body.formatted("").replace("\"Googlebot\"", "\"Googlebot\",\"failOpenPlaces\":[\"WRITE\"],\"failOpenMinutes\":30");
            var savedOutage = sendJson("PUT", "/api/admin/bot-block/turnstile", ADMIN, PASSWORD, outage);
            assertThat(savedOutage.statusCode()).as(savedOutage.body()).isEqualTo(200);
            assertThat(JsonPath.<Integer>read(savedOutage.body(), "$.failOpenMinutes")).isEqualTo(30);
            assertThat(JsonPath.<java.util.List<String>>read(savedOutage.body(), "$.places[?(@.failOpen == true)].id"))
                    .containsExactly("WRITE");
            assertThat(setting(TurnstileSettings.FAIL_OPEN_PLACES_KEY)).isEqualTo("WRITE");
            assertThat(setting(TurnstileSettings.FAIL_OPEN_MINUTES_KEY)).isEqualTo("30");
            var badMinutes = sendJson("PUT", "/api/admin/bot-block/turnstile", ADMIN, PASSWORD, outage.replace("30", "0"));
            assertThat(badMinutes.statusCode()).isEqualTo(400);
            assertThat(badMinutes.body()).contains("1~180분");
            var badOutagePlace = sendJson("PUT", "/api/admin/bot-block/turnstile", ADMIN, PASSWORD,
                    outage.replace("[\"WRITE\"],\"failOpenMinutes\"", "[\"NOWHERE\"],\"failOpenMinutes\""));
            assertThat(badOutagePlace.statusCode()).isEqualTo(400);

            var settings = sendJson("GET", "/api/admin/settings", ADMIN, PASSWORD, "");
            assertThat(settings.body()).doesNotContain(SECRET).contains("\"settingKey\":\"turnstile.secret_key\",\"settingValue\":\"********\"");
            var masked = sendJson("PUT", "/api/admin/settings", ADMIN, PASSWORD,
                    "{\"settingKey\":\"turnstile.secret_key\",\"settingValue\":\"********\",\"valueType\":\"STRING\"}");
            assertThat(masked.statusCode()).as(masked.body()).isEqualTo(200);
            assertThat(jdbcTemplate.queryForObject("SELECT setting_value FROM site_settings WHERE setting_key = ?", String.class,
                    TurnstileSettings.SECRET_KEY_KEY)).as("saving the mask keeps the key").isEqualTo(SECRET);
            assertThat(String.valueOf(lastAudit("SITE_SETTING_UPDATE"))).doesNotContain(SECRET);

            var noKey = sendJson("PUT", "/api/admin/bot-block/turnstile", ADMIN, PASSWORD,
                    body.formatted("").replace("new-site-key", ""));
            assertThat(noKey.statusCode()).isEqualTo(400);
            assertThat(noKey.body()).contains("사이트 키와 비밀 키");
            var badPlace = sendJson("PUT", "/api/admin/bot-block/turnstile", ADMIN, PASSWORD,
                    body.formatted("").replace("\"WRITE\"", "\"NOWHERE\""));
            assertThat(badPlace.statusCode()).isEqualTo(400);
            var badHours = sendJson("PUT", "/api/admin/bot-block/turnstile", ADMIN, PASSWORD,
                    body.formatted("").replace("12", "0"));
            assertThat(badHours.statusCode()).isEqualTo(400);
        } finally {
            off();
            set(TurnstileSettings.SITE_WHEN_BUSY_KEY, "true");
            set(TurnstileSettings.SITE_KEY_KEY, "test-site-key");
            set(TurnstileSettings.SECRET_KEY_KEY, SECRET);
            set(TurnstileSettings.FAIL_OPEN_PLACES_KEY, TurnstileSettings.DEFAULT_FAIL_OPEN_PLACES);
            set(TurnstileSettings.FAIL_OPEN_MINUTES_KEY, String.valueOf(TurnstileSettings.DEFAULT_FAIL_OPEN_MINUTES));
        }
    }

    private String setting(String key) {
        return jdbcTemplate.queryForObject("SELECT setting_value FROM site_settings WHERE setting_key = ?", String.class, key);
    }

    private HttpClient adminClient() throws Exception {
        var admin = browser();
        login(admin, ADMIN, PASSWORD);
        return admin;
    }

}
