package com.javaboard.security.restriction;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.service.point.PointSettings;
import com.javaboard.service.restriction.SiteRestrictions;
import com.javaboard.controller.board.BoardWebTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * What members and visitors are refused, on the site and in the member app, while administrators closed something
 * (이용 제한), what stays open, and that administrators go on. Signing up through an SNS account is in
 * {@link SocialSignupClosedTest}, AI apps in {@code McpWritingSecurityTest}.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class SiteRestrictionTest extends BoardWebTest {

    private static final String LIST = "/boards/rstr_board";
    private static final String APP_POSTS = "/api/v1/boards/rstr_board/articles";

    private Board board;
    private long post;

    @BeforeAll
    void seed() throws Exception {
        members(Map.of("rstr-writer", "제한글쓴이", "rstr-reader", "제한읽는이", "rstr-leaver", "제한탈퇴"));
        members().admin("rstr-admin", PASSWORD, AdminRole.SUPER_ADMIN);
        board = board(openGroup("rstr_group", "제한 그룹"), "rstr_board", "제한 게시판", true);
        post = write(member("rstr-writer"), board, "막기 전의 글", "본문");
    }

    @AfterEach
    void open() {
        siteSettings().restore();
    }

    private void close(String key) {
        siteSettings().set(SiteRestrictions.NOTICE_KEY, "점검하고 있습니다.\n곧 다시 엽니다.");
        siteSettings().set(key, true);
    }

    private static void refused(HttpResponse<String> answer, String code, String said) {
        assertThat(answer.statusCode()).as(answer.body()).isEqualTo(403);
        assertThat((String) JsonPath.read(answer.body(), "$.code")).isEqualTo(code);
        assertThat((String) JsonPath.read(answer.body(), "$.detail")).startsWith(said).contains("점검하고 있습니다. 곧 다시 엽니다.");
    }

    private int posts() {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM articles WHERE board_id = ?", Integer.class, board.getId());
    }

    private int pointRows(String username) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM point_histories WHERE user_id = ?", Integer.class,
                Long.valueOf(userId(username)));
    }

    private int accounts(String username) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM users WHERE username = ?", Integer.class, username);
    }

    @Test
    void whileSigningUpIsClosedNobodySignsUpAndMembersGoOn() throws Exception {
        var visitor = browser();
        var opened = filledIn(visitor, "/register", signUpFields("rstrnew", PASSWORD, "제한새회원", "rstrnew@example.com"));
        close(SiteRestrictions.SIGNUP_CLOSED_KEY);

        assertThat(page(visitor, "/register")).contains("지금은 회원가입을 받지 않습니다.", "점검하고 있습니다.").doesNotContain("name=\"username\"");
        assertThat(location(postForm(visitor, "/register", opened))).as("a form opened before").isEqualTo("/register");
        refused(appSignUp("rstrnew", PASSWORD, "제한새회원", "rstrnew@example.com"), "SIGNUP_CLOSED", SiteRestrictions.SIGNUP_CLOSED);
        assertThat(accounts("rstrnew")).isZero();

        var member = member("rstr-writer");
        write(member, board, "가입만 막은 때의 글", "본문");
        assertThat(page(member, LIST)).contains("가입만 막은 때의 글").doesNotContain("id=\"read-only-bar\"");
        assertThat(appSignIn("rstr-writer", PASSWORD).statusCode()).isEqualTo(200);
    }

    @Test
    void whileReadOnlyMembersReadAndWriteNothing() throws Exception {
        var member = member("rstr-writer");
        var form = filledIn(member, LIST + "/write", fields("읽기 전용 때의 글", "본문", false));
        var token = appToken("rstr-writer", PASSWORD);
        assertThat(appCall("GET", "/api/v1/app", null, null).body()).contains("\"readOnly\":false", "\"readOnlyReason\":null");
        close(SiteRestrictions.READ_ONLY_KEY);
        assertThat(appCall("GET", "/api/v1/app", null, null).body()).contains("\"readOnly\":true", "점검하고 있습니다. 곧 다시 엽니다.");
        int before = posts();

        assertThat(page(member, LIST + "/" + post)).contains("id=\"read-only-bar\"", "점검하고 있습니다. 곧 다시 엽니다.", "막기 전의 글");
        var asPage = postForm(member, LIST + "/write", form);
        assertThat(asPage.statusCode()).isEqualTo(403);
        assertThat(asPage.body()).contains(SiteRestrictions.READ_ONLY, "점검하고 있습니다.");
        assertThat(get(member, LIST + "/write").statusCode()).as("the form itself").isEqualTo(403);
        refused(appCall("POST", APP_POSTS, token, "{\"title\":\"앱 글\",\"content\":\"본문\"}"), "READ_ONLY", SiteRestrictions.READ_ONLY);
        assertThat(appCall("GET", APP_POSTS, token, null).statusCode()).isEqualTo(200);
        for (var path : new String[]{"/attendance", "/games/snail/play", "/messages/write", LIST + "/" + post + "/vote",
                "/an/address/no/feature/has/yet"}) {
            var answer = member.send(request(path).POST(java.net.http.HttpRequest.BodyPublishers.noBody()).build(),
                    HttpResponse.BodyHandlers.ofString());
            refused(answer, "READ_ONLY", SiteRestrictions.READ_ONLY);
        }
        assertThat(posts()).isEqualTo(before);
    }

    @Test
    void whileReadOnlyAdministratorsWrite() throws Exception {
        close(SiteRestrictions.READ_ONLY_KEY);
        var admin = browser();
        login(admin, "rstr-admin", PASSWORD);
        long written = write(admin, board, "관리자의 글", "본문");
        assertThat(page(member("rstr-reader"), LIST + "/" + written)).contains("관리자의 글");
        // The same account signed in as a member is a member.
        assertThat(get(member("rstr-reader"), LIST + "/write").statusCode()).isEqualTo(403);
    }

    @Test
    void whileReadOnlySigningInAndLeavingWorkAndNothingIsEarned() throws Exception {
        siteSettings().set(PointSettings.ENABLED_KEY, true);
        siteSettings().set(PointSettings.LOGIN_KEY, 10);
        close(SiteRestrictions.READ_ONLY_KEY);
        var reader = member("rstr-reader");
        page(reader, LIST + "/" + post);
        assertThat(pointRows("rstr-reader")).isZero();
        // Mail is off here, so recovery answers 404: it was let through, not refused.
        assertThat(submitForm(browser(), "/login", "/find-password", Map.of("username", "nobody", "email", "nobody@example.com"))
                .statusCode()).isEqualTo(404);

        var leaver = appToken("rstr-leaver", PASSWORD);
        var left = appCall("DELETE", "/api/v1/me", leaver, "{\"password\":\"" + PASSWORD + "\"}");
        assertThat(left.statusCode()).as(left.body()).isLessThan(300);
        assertThat(location(submitForm(reader, "/", "/logout", Map.of()))).isNotNull();
    }

    @Test
    void whileMembersMayNotSignInTheyAreVisitorsAndComeBackSignedIn() throws Exception {
        var member = member("rstr-writer");
        HttpClient visitor = browser();
        var form = filledIn(visitor, "/login", Map.of("username", "rstr-reader", "password", PASSWORD));
        var tokens = appSignIn("rstr-writer", PASSWORD).body();
        String access = JsonPath.read(tokens, "$.tokens.accessToken");
        String refresh = JsonPath.read(tokens, "$.tokens.refreshToken");
        close(SiteRestrictions.SIGN_IN_CLOSED_KEY);

        assertThat(page(member, LIST)).doesNotContain("제한글쓴이님").contains("href=\"/login");
        assertThat(location(get(member, "/my/profile"))).startsWith("/login");
        assertThat(page(member, "/login")).contains("지금은 로그인할 수 없습니다.", "점검하고 있습니다.").doesNotContain("name=\"password\"");
        assertThat(location(postForm(visitor, "/login", form))).as("a form opened before").isEqualTo("/login");
        assertThat(location(get(visitor, "/my/profile"))).startsWith("/login");
        assertThat(page(visitor, "/register")).as("nobody could sign in after").contains("지금은 회원가입을 받지 않습니다.");

        refused(appSignIn("rstr-writer", PASSWORD), "SIGN_IN_CLOSED", SiteRestrictions.SIGN_IN_CLOSED);
        refused(appCall("GET", "/api/v1/me", access, null), "SIGN_IN_CLOSED", SiteRestrictions.SIGN_IN_CLOSED);
        refused(appCall("POST", "/api/v1/auth/refresh", null, "{\"refreshToken\":\"" + refresh + "\"}"), "SIGN_IN_CLOSED",
                SiteRestrictions.SIGN_IN_CLOSED);
        assertThat(appCall("GET", APP_POSTS, access, null).statusCode()).as("read as a visitor").isEqualTo(200);

        var admin = browser();
        login(admin, "rstr-admin", PASSWORD);
        write(admin, board, "로그인을 막은 때 관리자의 글", "본문");

        open();
        assertThat(get(member, "/my/profile").statusCode()).as("the session was kept").isEqualTo(200);
        assertThat(appCall("GET", "/api/v1/me", access, null).statusCode()).isEqualTo(200);
    }
}
