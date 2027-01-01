package com.javaboard.security;

import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.support.FakeSocialServer;
import com.javaboard.support.SocialWebTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * "로그인 유지" ({@link KeepSignedIn}): the members' login page offers it while the site setting is on, a login with
 * it keeps its session for the set days with a cookie that outlives the browser, a login without it is the usual
 * session, the SNS buttons on that page follow the box and the settings alike, and the administrators' login neither
 * shows nor honours it. Usernames start with "keep-".
 */
class KeepSignedInTest extends SocialWebTest {

    private static final String PASSWORD = "Keep!pass1";
    private static final String BOX = "name=\"keep\"";

    @Autowired
    private UserRepository users;

    @Autowired
    private AdminUserRepository adminUsers;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @AfterEach
    void defaults() {
        set(KeepSignedIn.ENABLED_KEY, "true");
        set(KeepSignedIn.DAYS_KEY, "30");
    }

    private void set(String key, String value) {
        siteSettings().set(key, value);
    }

    private void member(String username) {
        users.save(new User(username, passwordEncoder.encode(PASSWORD)));
    }

    private HttpResponse<String> signIn(String page, String username, boolean keep) throws Exception {
        var fields = keep
                ? Map.of("username", username, "password", PASSWORD, KeepSignedIn.PARAMETER, "true")
                : Map.of("username", username, "password", PASSWORD);
        return submitForm(browser(), page, page, fields);
    }

    private static String sessionCookie(HttpResponse<String> answer) {
        return answer.headers().allValues("Set-Cookie").stream()
                .filter(cookie -> cookie.startsWith("SESSION=")).reduce((first, last) -> last).orElseThrow();
    }

    /** How long the member's newest session may stay idle. */
    private int idleSeconds(String username) {
        return jdbcTemplate.queryForList("SELECT MAX_INACTIVE_INTERVAL FROM SPRING_SESSION WHERE PRINCIPAL_NAME = ? "
                + "ORDER BY CREATION_TIME DESC", Integer.class, username).getFirst();
    }

    @Test
    void aLoginWithTheBoxTickedIsKeptForTheSetDaysAndOneWithoutIsTheUsualSession() throws Exception {
        member("keep-ticked");
        member("keep-plain");
        assertThat(get(browser(), MEMBER_LOGIN).body()).contains(BOX, "로그인 유지");
        set(KeepSignedIn.DAYS_KEY, "7");

        var kept = signIn(MEMBER_LOGIN, "keep-ticked", true);
        assertThat(location(kept)).isEqualTo("/");
        assertThat(sessionCookie(kept)).as("a cookie that outlives the browser").containsIgnoringCase("Max-Age=");
        assertThat(idleSeconds("keep-ticked")).isEqualTo((int) Duration.ofDays(7).toSeconds());

        var plain = signIn(MEMBER_LOGIN, "keep-plain", false);
        assertThat(location(plain)).isEqualTo("/");
        assertThat(sessionCookie(plain)).as("gone when the browser closes").doesNotContainIgnoringCase("Max-Age=");
        assertThat(idleSeconds("keep-plain")).isLessThanOrEqualTo((int) Duration.ofHours(1).toSeconds());
    }

    /** Staying signed in must not cost the daily sign-in points: the first page of a day counts as that day's sign-in. */
    @Test
    void theFirstPageOfADayCountsAsThatDaysSignInWhileKept() throws Exception {
        member("keep-daily");
        member("keep-once");
        set("point.enabled", "true");
        try {
            var kept = browser();
            submitForm(kept, MEMBER_LOGIN, MEMBER_LOGIN,
                    Map.of("username", "keep-daily", "password", PASSWORD, KeepSignedIn.PARAMETER, "true"));
            long first = points("keep-daily");
            assertThat(first).isPositive();
            get(kept, "/");
            assertThat(points("keep-daily")).as("the same day").isEqualTo(first);

            var plain = browser();
            submitForm(plain, MEMBER_LOGIN, MEMBER_LOGIN, Map.of("username", "keep-once", "password", PASSWORD));
            var yesterday = Timestamp.from(Instant.now().minus(Duration.ofDays(1)).truncatedTo(ChronoUnit.MILLIS));
            for (var name : List.of("keep-daily", "keep-once")) {
                daysPass(name, yesterday);
            }
            get(kept, "/");
            get(kept, "/notifications");
            get(plain, "/");
            assertThat(points("keep-daily")).as("a new day, once").isEqualTo(first * 2);
            assertThat(lastLogin("keep-daily")).isAfter(Timestamp.from(yesterday.toInstant().plus(Duration.ofHours(12))));
            assertThat(points("keep-once")).as("an ordinary session").isEqualTo(first);
            assertThat(lastLogin("keep-once")).isEqualTo(yesterday);
        } finally {
            set("point.enabled", "false");
            }
    }

    /** As if the member's last sign-in, its points and the day their session counted were yesterday's. */
    private void daysPass(String username, Timestamp yesterday) {
        jdbcTemplate.update("UPDATE users SET last_login_at = ? WHERE username = ?", yesterday, username);
        jdbcTemplate.update("UPDATE point_once SET ref_id = '2000-01-01' WHERE user_id = (SELECT id FROM users WHERE username = ?)",
                username);
        jdbcTemplate.update("DELETE FROM SPRING_SESSION_ATTRIBUTES WHERE ATTRIBUTE_NAME = ? AND SESSION_PRIMARY_ID IN "
                + "(SELECT PRIMARY_ID FROM SPRING_SESSION WHERE PRINCIPAL_NAME = ?)", KeptSignInDay.DAY_ATTRIBUTE, username);
    }

    private long points(String username) {
        return jdbcTemplate.queryForObject("SELECT points FROM users WHERE username = ?", Long.class, username);
    }

    private Timestamp lastLogin(String username) {
        return jdbcTemplate.queryForObject("SELECT last_login_at FROM users WHERE username = ?", Timestamp.class, username);
    }

    /** The buttons' links carry the tick (site-ui/sign-in.js); it waits in the session while the browser is at the SNS. */
    @Test
    void theBoxCountsForTheSnsButtonsWithTheSameSettings() throws Exception {
        var start = "/oauth2/authorization/naver";
        var ticked = start + "?keep=true";
        var naver = new FakeSocialServer.User("naver-keep-1", "keep.sns@example.com", "유지에스엔에스");

        // Signing up on the way: the tick lasts until the browser is signed in.
        PROVIDERS.nextUser("naver", naver);
        var joining = browser();
        assertThat(finishAtProvider(joining, ticked)).isEqualTo("/register/social");
        var joined = submitForm(joining, "/register/social", "/register/social",
                socialSignUp(naver.nickname(), naver.email()));
        assertThat(location(joined)).isEqualTo("/");
        assertThat(sessionCookie(joined)).as("a cookie that outlives the browser").containsIgnoringCase("Max-Age=");
        var username = jdbcTemplate.queryForObject("SELECT u.username FROM users u JOIN user_profiles p ON p.user_id = u.id "
                + "WHERE p.email = ?", String.class, naver.email());
        assertThat(idleSeconds(username)).isEqualTo((int) Duration.ofDays(30).toSeconds());

        set(KeepSignedIn.DAYS_KEY, "7");
        var kept = signInWithNaver(browser(), ticked, naver);
        assertThat(sessionCookie(kept)).containsIgnoringCase("Max-Age=");
        assertThat(idleSeconds(username)).isEqualTo((int) Duration.ofDays(7).toSeconds());

        // Ticked and given up at the SNS, then started again without the tick: the last choice counts.
        var changed = browser();
        assertThat(get(changed, ticked).statusCode()).isEqualTo(302);
        expectTheUsualSession(signInWithNaver(changed, start, naver), username);

        set(KeepSignedIn.ENABLED_KEY, "false");
        expectTheUsualSession(signInWithNaver(browser(), ticked, naver), username);
    }

    /** Linking or confirming who they are takes a kept member to an SNS and back: they stay kept. */
    @Test
    void aKeptMemberStaysKeptAfterGoingToAnSnsAndBack() throws Exception {
        members().member("keep-trip", PASSWORD, "유지왕복이");
        var browser = browser();
        submitForm(browser, MEMBER_LOGIN, MEMBER_LOGIN,
                Map.of("username", "keep-trip", "password", PASSWORD, KeepSignedIn.PARAMETER, "true"));
        var row = "/my/profile?edit=social";
        submitForm(browser, row, "/my/social/naver/link", Map.of("edit", "social", "currentPassword", PASSWORD));
        PROVIDERS.nextUser("naver", new FakeSocialServer.User("naver-keep-trip", "keep.trip@example.com", "유지왕복"));
        var back = providerAnswer(browser, "/oauth2/authorization/naver");
        assertThat(location(back)).isEqualTo("/my/profile?linked");
        assertThat(sessionCookie(back)).as("a cookie that outlives the browser").containsIgnoringCase("Max-Age=");
        assertThat(idleSeconds("keep-trip")).isEqualTo((int) Duration.ofDays(30).toSeconds());
        // The app's sign-in in this browser gives the session a new id too.
        PROVIDERS.nextUser("naver", new FakeSocialServer.User("naver-keep-app", "keep.app@example.com", "앱에서"));
        get(browser, "/app/social/naver?challenge=" + "a".repeat(43));
        assertThat(sessionCookie(providerAnswer(browser, "/oauth2/authorization/naver"))).containsIgnoringCase("Max-Age=");
        assertThat(get(browser, "/my/profile").statusCode()).as("still signed in").isEqualTo(200);
    }

    private HttpResponse<String> signInWithNaver(HttpClient browser, String start, FakeSocialServer.User user) throws Exception {
        PROVIDERS.nextUser("naver", user);
        var answer = providerAnswer(browser, start);
        assertThat(location(answer)).isEqualTo("/");
        return answer;
    }

    private void expectTheUsualSession(HttpResponse<String> answer, String username) {
        assertThat(sessionCookie(answer)).as("gone when the browser closes").doesNotContainIgnoringCase("Max-Age=");
        assertThat(idleSeconds(username)).isLessThanOrEqualTo((int) Duration.ofHours(1).toSeconds());
    }

    @Test
    void whileTheSettingIsOffThePageHasNoBoxAndTheParameterIsIgnored() throws Exception {
        member("keep-off");
        set(KeepSignedIn.ENABLED_KEY, "false");

        assertThat(get(browser(), MEMBER_LOGIN).body()).doesNotContain(BOX, "로그인 유지");
        var answer = signIn(MEMBER_LOGIN, "keep-off", true);
        assertThat(location(answer)).isEqualTo("/");
        assertThat(sessionCookie(answer)).doesNotContainIgnoringCase("Max-Age=");
        assertThat(idleSeconds("keep-off")).isLessThanOrEqualTo((int) Duration.ofHours(1).toSeconds());
    }

    @Test
    void theAdministratorsLoginNeitherShowsNorHonoursIt() throws Exception {
        adminUsers.save(new AdminUser(users.save(new User("keep-admin", passwordEncoder.encode(PASSWORD))),
                AdminRole.SUPER_ADMIN));

        assertThat(get(browser(), ADMIN_LOGIN).body()).doesNotContain(BOX, "로그인 유지");
        var answer = signIn(ADMIN_LOGIN, "keep-admin", true);
        assertThat(location(answer)).startsWith("/admin");
        assertThat(sessionCookie(answer)).doesNotContainIgnoringCase("Max-Age=");
        assertThat(idleSeconds("keep-admin")).isLessThanOrEqualTo((int) Duration.ofHours(1).toSeconds());
    }
}
